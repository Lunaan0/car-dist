package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawalItem;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistUserBankCard;
import com.ruoyi.backend.entity.dto.AppReferralWithdrawalCreateDTO;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.entity.vo.AppReferralWithdrawalVO;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalItemMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 车主推广收益钱包与指定金额提现。 */
@Service
@RequiredArgsConstructor
public class OwnerReferralWithdrawalService {
    private static final Set<String> OCCUPIED = Set.of("reserved", "paid");

    private final DistReferralIncomeDetailService incomeService;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final DistFinanceWithdrawalItemMapper itemMapper;
    private final IDistUserBankCardService bankCardService;
    private final IDeliveryRuleConfigService ruleConfigService;
    private final IDistFinanceCenterService financeCenterService;

    public AppReferralIncomeVO.WalletVO wallet(Long userId) {
        List<DistReferralIncomeDetail> incomes = incomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getUserId, userId));
        long frozen = sumIncome(incomes, "pending");
        // 新编排使用 available 表示交车后已解冻，V3 历史链路使用 settled；两者都属于可提现本金。
        long earned = sumIncome(incomes, "available") + sumIncome(incomes, "settled");
        List<DistFinanceWithdrawal> withdrawals = withdrawalMapper.selectList(
            new LambdaQueryWrapper<DistFinanceWithdrawal>()
                .eq(DistFinanceWithdrawal::getApplicantUserId, userId));
        long withdrawing = withdrawals.stream()
            .filter(item -> "pending".equals(item.getAuditStatus()) || "approved".equals(item.getAuditStatus()))
            .mapToLong(item -> value(item.getApplyAmountCents())).sum();
        long withdrawn = withdrawals.stream().filter(item -> "paid".equals(item.getAuditStatus()))
            .mapToLong(item -> value(item.getApplyAmountCents())).sum();
        long threshold = value(ruleConfigService.getConfig().getWithdrawThresholdCents());
        return AppReferralIncomeVO.WalletVO.builder()
            .frozenAmountCents(frozen)
            .availableAmountCents(Math.max(0L, earned - withdrawing - withdrawn))
            .withdrawingAmountCents(withdrawing)
            .withdrawnAmountCents(withdrawn)
            .totalAmountCents(frozen + earned)
            .withdrawThresholdCents(threshold)
            .bankCard(bankCardService.getCurrentBankCard(userId))
            .hasPendingWithdrawal(withdrawing > 0L)
            .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public AppReferralWithdrawalVO create(Long userId, AppReferralWithdrawalCreateDTO dto) {
        if (dto == null || dto.getAmountCents() == null || dto.getAmountCents() <= 0L) {
            throw new ServiceException("提现金额必须大于0");
        }
        String requestId = dto.getIdempotencyKey() == null ? null : dto.getIdempotencyKey().trim();
        if (requestId == null || requestId.isEmpty()) {
            throw new ServiceException("提现幂等键不能为空");
        }
        // DTO 已经以“分”为整数接收金额，这里再次限制范围，避免异常客户端传入
        // 溢出值导致财务台账分配出现负数或超大金额。
        if (dto.getAmountCents() > 1_000_000_000_000L) {
            throw new ServiceException("提现金额超出系统允许范围");
        }
        DistFinanceWithdrawal existing = findByRequest(userId, requestId);
        if (existing != null) return toVO(existing);

        long threshold = value(ruleConfigService.getConfig().getWithdrawThresholdCents());
        if (dto.getAmountCents() < threshold) throw new ServiceException("提现金额未达到最低提现金额");
        if (withdrawalMapper.selectCount(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, userId)
            .in(DistFinanceWithdrawal::getAuditStatus, "pending", "approved")) > 0) {
            throw new ServiceException("已有提现申请正在处理中");
        }
        DistUserBankCard bankCard = bankCardService.getCurrentBankCardEntity(userId);
        if (bankCard == null || !bankCard.getId().equals(dto.getBankCardId())) {
            throw new ServiceException("收款银行卡已变化，请刷新后重试");
        }

        // 先把刚解冻的推荐收益同步为财务台账，再锁定可分配余额。
        financeCenterService.syncBusinessLedgers();
        List<DistFinanceLedger> ledgers = ledgerMapper.selectReferralWithdrawableForUpdate(userId);
        Map<Long, Long> occupied = occupiedAmounts(ledgers);
        long available = ledgers.stream().mapToLong(item ->
            Math.max(0L, value(item.getAmountCents()) - occupied.getOrDefault(item.getId(), 0L))).sum();
        if (dto.getAmountCents() > available) throw new BalanceChangedException(available);

        DistFinanceWithdrawal withdrawal = new DistFinanceWithdrawal();
        withdrawal.setWithdrawalNo("FW" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        withdrawal.setClientRequestId(requestId);
        withdrawal.setApplicantUserId(userId);
        withdrawal.setApplicantName(bankCard.getCardHolder());
        withdrawal.setBankCardId(bankCard.getId());
        withdrawal.setBankName(bankCard.getBankName());
        withdrawal.setBankCardCiphertext(bankCard.getBankCardCiphertext());
        withdrawal.setCardHolder(bankCard.getCardHolder());
        withdrawal.setApplyAmountCents(dto.getAmountCents());
        withdrawal.setAuditStatus("pending");
        withdrawal.setCreateBy("owner-referral-app");
        try {
            withdrawalMapper.insert(withdrawal);
        } catch (DuplicateKeyException duplicate) {
            // 普通 SELECT 在 MySQL REPEATABLE READ 下会复用本事务开始时的快照；使用
            // SELECT ... FOR UPDATE 强制当前读，才能在同一幂等键的并发提交后稳定返回原申请。
            DistFinanceWithdrawal concurrent = withdrawalMapper.selectByUserAndRequestForUpdate(userId, requestId);
            if (concurrent != null) return toVO(concurrent);
            throw duplicate;
        }

        long remaining = dto.getAmountCents();
        for (DistFinanceLedger ledger : ledgers) {
            long residual = Math.max(0L, value(ledger.getAmountCents())
                - occupied.getOrDefault(ledger.getId(), 0L));
            if (residual == 0L) continue;
            long allocated = Math.min(residual, remaining);
            DistFinanceWithdrawalItem item = new DistFinanceWithdrawalItem();
            item.setWithdrawalId(withdrawal.getId());
            item.setLedgerId(ledger.getId());
            item.setAllocatedAmountCents(allocated);
            item.setAllocationStatus("reserved");
            item.setCreateBy("owner-referral-app");
            itemMapper.insert(item);
            if (allocated == residual) {
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, ledger.getId())
                    .in(DistFinanceLedger::getLedgerStatus, "available", "settled")
                    .isNull(DistFinanceLedger::getWithdrawalId)
                    .set(DistFinanceLedger::getWithdrawalId, withdrawal.getId())
                    .set(DistFinanceLedger::getLedgerStatus, "withdrawing"));
            }
            remaining -= allocated;
            if (remaining == 0L) break;
        }
        if (remaining != 0L) throw new BalanceChangedException(Math.max(0L, dto.getAmountCents() - remaining));
        return toVO(withdrawal);
    }

    public Page<AppReferralWithdrawalVO> history(Long userId, Integer pageNum, Integer pageSize) {
        int current = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int size = pageSize == null ? 20 : Math.min(Math.max(pageSize, 1), 100);
        Page<DistFinanceWithdrawal> page = withdrawalMapper.selectPage(new Page<>(current, size),
            new LambdaQueryWrapper<DistFinanceWithdrawal>()
                .eq(DistFinanceWithdrawal::getApplicantUserId, userId)
                .orderByDesc(DistFinanceWithdrawal::getId));
        Page<AppReferralWithdrawalVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(this::toVO).toList());
        return result;
    }

    private DistFinanceWithdrawal findByRequest(Long userId, String requestId) {
        return withdrawalMapper.selectOne(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, userId)
            .eq(DistFinanceWithdrawal::getClientRequestId, requestId)
            .last("LIMIT 1"), false);
    }

    private Map<Long, Long> occupiedAmounts(List<DistFinanceLedger> ledgers) {
        if (ledgers.isEmpty()) return Map.of();
        List<Long> ids = ledgers.stream().map(DistFinanceLedger::getId).toList();
        Map<Long, Long> result = new HashMap<>();
        itemMapper.selectList(new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
            .in(DistFinanceWithdrawalItem::getLedgerId, ids)
            .in(DistFinanceWithdrawalItem::getAllocationStatus, OCCUPIED))
            .forEach(item -> result.merge(item.getLedgerId(), value(item.getAllocatedAmountCents()), Long::sum));
        return result;
    }

    private long sumIncome(List<DistReferralIncomeDetail> incomes, String status) {
        return incomes.stream().filter(item -> status.equals(item.getIncomeStatus()))
            .mapToLong(item -> value(item.getAmountCents())).sum();
    }

    private AppReferralWithdrawalVO toVO(DistFinanceWithdrawal item) {
        String statusText = switch (String.valueOf(item.getAuditStatus())) {
            case "pending" -> "待审核"; case "approved" -> "待付款";
            case "paid" -> "已到账"; case "rejected" -> "已驳回";
            case "cancelled" -> "已取消"; default -> "处理中";
        };
        return AppReferralWithdrawalVO.builder()
            .id(item.getId()).withdrawalNo(item.getWithdrawalNo())
            .amountCents(item.getApplyAmountCents()).status(item.getAuditStatus())
            .statusText(statusText).bankName(item.getBankName()).cardHolder(item.getCardHolder())
            .createTime(DateUtils.toLocalDateTime(item.getCreateTime())).paidTime(item.getPaidTime())
            .auditRemark(item.getAuditRemark()).build();
    }

    private long value(Long amount) { return amount == null ? 0L : amount; }

    /** 提交瞬间余额变化时，让 App 同时拿到最新可用金额而不是只显示泛化错误。 */
    public static class BalanceChangedException extends RuntimeException {
        private final long availableCents;

        public BalanceChangedException(long availableCents) {
            super("可提现余额已变化，请核对后重新提交");
            this.availableCents = availableCents;
        }

        public long getAvailableCents() { return availableCents; }
    }
}
