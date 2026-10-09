package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawalItem;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserBankCard;
import com.ruoyi.server.entity.dto.AppMonthlyDividendWithdrawalCreateDTO;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.vo.MonthlyDividendWithdrawalOverviewVO;
import com.ruoyi.server.entity.vo.MonthlyDividendWithdrawalRecordVO;
import com.ruoyi.server.entity.vo.MonthlyDividendWithdrawalResultVO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalItemMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 区域代理月度分红提现服务。
 *
 * <p>区域代理不读取订单级收益归属，提现只消费封账后生成的 {@code monthly_dividend} 税后台账。
 * 金额和台账范围全部由服务端实时计算，避免客户端将其他角色、其他类型或未入账收益带入提现申请。</p>
 */
@Service
@RequiredArgsConstructor
public class AgentMonthlyDividendWithdrawalService {
    @Autowired private WithdrawalRequestConsistencyService withdrawalConsistency;
    @Autowired private MoneyPayoutHistoryService payoutHistory;
    private static final String LEDGER_TYPE_MONTHLY_DIVIDEND = "monthly_dividend";
    private static final String LEDGER_STATUS_SETTLED = "settled";
    private static final String LEDGER_STATUS_WITHDRAWING = "withdrawing";
    private static final Set<String> OCCUPIED_ALLOCATION_STATUSES = Set.of("reserved", "paid");
    private static final Set<String> HISTORY_STATUS_GROUPS = Set.of("all", "processing", "paid", "failed");
    private static final Set<DistUserRoleType> REGIONAL_AGENT_ROLES = Set.of(
        DistUserRoleType.PROVINCE_AGENT, DistUserRoleType.CITY_AGENT, DistUserRoleType.DISTRICT_AGENT);

    private final DistUserMapper distUserMapper;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final DistFinanceWithdrawalItemMapper withdrawalItemMapper;
    private final IDistUserBankCardService bankCardService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    /**
     * 团队分红追偿为新增能力，使用字段注入保留旧测试/调用方的构造器兼容性。
     * 生产环境由 Spring 注入；旧调用路径没有该依赖时按未发生追偿处理。
     */
    @Autowired
    private TeamDividendRecoveryService teamDividendRecoveryService;
    @Autowired private MoneyPayoutPreparationService payoutPreparation;
    @Autowired private IBusinessOutboxService businessOutboxService;

    public MonthlyDividendWithdrawalOverviewVO getOverview(Long agentId) {
        requireRegionalAgent(agentId);
        WalletAmounts amounts = calculateWalletAmounts(agentId);
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        Long threshold = config == null ? 0L : config.getWithdrawThresholdCents();
        return MonthlyDividendWithdrawalOverviewVO.builder()
            .totalSettledAmountCents(amounts.totalSettledAmountCents())
            .availableAmountCents(amounts.availableAmountCents())
            .withdrawingAmountCents(amounts.withdrawingAmountCents())
            .withdrawnAmountCents(amounts.withdrawnAmountCents())
            .withdrawThresholdCents(threshold == null ? 0L : threshold)
            .bankCard(bankCardService.getCurrentBankCard(agentId))
            .hasPendingWithdrawal(hasPendingWithdrawal(agentId))
            .build();
    }

    /**
     * 兼容旧 App 的全额入口。新客户端统一使用 createPartialWithdrawal，旧入口的金额规则保持不变。
     */
    @Transactional(rollbackFor = Exception.class)
    public MonthlyDividendWithdrawalResultVO createWithdrawal(Long agentId) {
        requireRegionalAgent(agentId);
        DistUserBankCard bankCard = bankCardService.getCurrentBankCardEntity(agentId);
        if (bankCard == null || bankCard.getId() == null) {
            throw new ServiceException("请先绑定提现银行卡");
        }
        if (hasPendingWithdrawal(agentId)) {
            throw new ServiceException("您已有一笔提现申请正在处理中，请等待审核完成后再发起");
        }
        WalletAmounts amounts = calculateWalletAmounts(agentId);
        if (amounts.availableAmountCents() <= 0L) {
            throw new ServiceException("当前没有可提现月度分红");
        }
        if (amounts.availableAmountCents() < withdrawThreshold()) {
            throw new ServiceException("当前可提现金额未达到最低提现门槛");
        }
        // 兼容入口同样进入部分分配引擎，避免已有“部分已付款”的最后一条台账被旧全额逻辑重复占用。
        AppMonthlyDividendWithdrawalCreateDTO dto = new AppMonthlyDividendWithdrawalCreateDTO();
        dto.setAmountCents(amounts.availableAmountCents());
        dto.setBankCardId(bankCard.getId());
        dto.setIdempotencyKey("legacy-monthly-dividend-" + IdUtils.fastSimpleUUID());
        return createPartialWithdrawal(agentId, dto);
    }

    /**
     * 区域分红的部分提现。锁定的是财务台账而非钱包余额字段，按最早封账台账优先分配，
     * 这样付款、驳回和取消都可复用财务中心现有的分配明细状态流转。
     */
    @Transactional(rollbackFor = Exception.class)
    public MonthlyDividendWithdrawalResultVO createPartialWithdrawal(Long agentId,
                                                                       AppMonthlyDividendWithdrawalCreateDTO dto) {
        DistUser agent = requireRegionalAgent(agentId);
        validateRequest(dto);
        String requestId = dto.getIdempotencyKey().trim();
        DistFinanceWithdrawal existing = findByRequest(agentId, requestId);
        if (existing != null) {
            return toResult(requireSameRequest(existing, agentId, dto));
        }

        long threshold = withdrawThreshold();
        if (dto.getAmountCents() < threshold) {
            throw new ServiceException("提现金额未达到最低提现门槛");
        }
        var payoutChannel = com.ruoyi.server.enums.WithdrawalPayoutChannel.fromValue(dto.getPayoutChannel());
        DistUserBankCard bankCard = payoutChannel == com.ruoyi.server.enums.WithdrawalPayoutChannel.BANK_TRANSFER
            ? bankCardService.getCurrentBankCardEntity(agentId) : null;
        if (payoutChannel == com.ruoyi.server.enums.WithdrawalPayoutChannel.BANK_TRANSFER
            && (bankCard == null || bankCard.getId() == null || bankCard.getBankName() == null || bankCard.getBankName().isBlank()
            || bankCard.getCardHolder() == null || bankCard.getCardHolder().isBlank()
            || bankCard.getBankCardCiphertext() == null || bankCard.getBankCardCiphertext().isBlank()
            || !bankCard.getId().equals(dto.getBankCardId()))) {
            throw new ServiceException("收款银行卡已变化，请刷新后重试");
        }

        // 当前读会等到同一批候选台账的前一笔申请完成冻结，再复查在途状态，避免并发产生两笔区域分红申请。
        List<DistFinanceLedger> ledgers = ledgerMapper.selectMonthlyDividendWithdrawableForUpdate(agentId);
        if (teamDividendRecoveryService != null) {
            teamDividendRecoveryService.collect(agentId);
        }
        // 同一幂等键的并发重试在等待台账锁后应返回原申请，而不是被“一笔在途”规则误报为失败。
        DistFinanceWithdrawal currentRequest = withdrawalMapper.selectByUserAndRequestForUpdate(agentId, requestId);
        if (currentRequest != null) {
            return toResult(requireSameRequest(currentRequest, agentId, dto));
        }
        if (withdrawalMapper.selectPendingMonthlyDividendWithdrawalForUpdate(agentId) != null) {
            throw new ServiceException("您已有一笔区域分红提现申请正在处理中，请等待审核完成后再发起");
        }
        Map<Long, Long> occupied = occupiedAmounts(ledgers);
        long available = ledgers.stream().mapToLong(ledger -> Math.max(0L,
            amount(ledger.getAmountCents()) - occupied.getOrDefault(ledger.getId(), 0L))).sum();
        if (dto.getAmountCents() > available) {
            throw new BalanceChangedException(available);
        }

        DistFinanceWithdrawal withdrawal = new DistFinanceWithdrawal();
        withdrawal.setWithdrawalNo("FW" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        withdrawal.setClientRequestId(requestId);
        withdrawal.setApplicantUserId(agentId);
        withdrawal.setApplicantName(bankCard == null ? agent.getRealName() : bankCard.getCardHolder());
        withdrawal.setPayoutChannel(payoutChannel.getValue()); withdrawal.setPayoutStatus("not_started");
        if (bankCard != null) {
            withdrawal.setBankCardId(bankCard.getId()); withdrawal.setBankName(bankCard.getBankName());
            withdrawal.setBankCardCiphertext(bankCard.getBankCardCiphertext()); withdrawal.setCardHolder(bankCard.getCardHolder());
        }
        withdrawal.setApplyAmountCents(dto.getAmountCents());
        withdrawal.setAuditStatus("pending");
        withdrawal.setRemark("区域代理月度分红提现申请");
        withdrawal.setCreateBy("agent-monthly-dividend-app");
        try {
            withdrawalMapper.insert(withdrawal);
        } catch (DuplicateKeyException duplicate) {
            // 唯一键使同一客户端请求只对应一张提现单；并发重复点击应返回原结果而不是重复冻结余额。
            DistFinanceWithdrawal concurrent = withdrawalMapper.selectByUserAndRequestForUpdate(agentId, requestId);
            if (concurrent != null) {
                return toResult(requireSameRequest(concurrent, agentId, dto));
            }
            throw duplicate;
        }

        if (payoutChannel != com.ruoyi.server.enums.WithdrawalPayoutChannel.BANK_TRANSFER) {
            var payout = payoutPreparation.prepare(withdrawal,
                payoutChannel == com.ruoyi.server.enums.WithdrawalPayoutChannel.ALIPAY_TRANSFER
                    ? com.ruoyi.server.config.MoneyGatewayProperties.Provider.ALIPAY : com.ruoyi.server.config.MoneyGatewayProperties.Provider.WECHAT,
                dto.getPayoutAccountId());
            withdrawal.setPayoutRequestId(payout.getRequestNo());
            if (withdrawalMapper.updateById(withdrawal) != 1) throw new ServiceException("提现出款请求号保存失败");
        }
        long remaining = dto.getAmountCents();
        for (DistFinanceLedger ledger : ledgers) {
            long residual = Math.max(0L, amount(ledger.getAmountCents())
                - occupied.getOrDefault(ledger.getId(), 0L));
            if (residual == 0L) {
                continue;
            }
            long allocated = Math.min(residual, remaining);
            DistFinanceWithdrawalItem item = new DistFinanceWithdrawalItem();
            item.setWithdrawalId(withdrawal.getId());
            item.setLedgerId(ledger.getId());
            item.setAllocatedAmountCents(allocated);
            item.setAllocationStatus("reserved");
            item.setCreateBy(withdrawal.getCreateBy());
            withdrawalItemMapper.insert(item);
            if (allocated == amount(ledger.getAmountCents()) && occupied.getOrDefault(ledger.getId(), 0L) == 0L) {
                // 只有首次占用整条原始台账才保留旧关联；已部分核销后的剩余金额继续由 item 留痕。
                if (ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, ledger.getId())
                    .eq(DistFinanceLedger::getLedgerStatus, LEDGER_STATUS_SETTLED)
                    .isNull(DistFinanceLedger::getWithdrawalId)
                    .set(DistFinanceLedger::getWithdrawalId, withdrawal.getId())
                    .set(DistFinanceLedger::getLedgerStatus, LEDGER_STATUS_WITHDRAWING)) != 1) {
                    throw new ServiceException("分红台账状态已变化，申请已回滚，请刷新后重试");
                }
            }
            remaining -= allocated;
            if (remaining == 0L) {
                break;
            }
        }
        if (remaining != 0L) {
            throw new BalanceChangedException(Math.max(0L, dto.getAmountCents() - remaining));
        }
        // 代理专用分配入口同样在冻结事务内登记财务审核待办和本人消息；重放原申请不重复登记。
        appendSubmissionEvents(withdrawal);
        return toResult(withdrawal);
    }

    private void appendSubmissionEvents(DistFinanceWithdrawal withdrawal) {
        String amount = java.math.BigDecimal.valueOf(withdrawal.getApplyAmountCents()).movePointLeft(2).toPlainString();
        String auditId = "withdrawal:audit:" + withdrawal.getId();
        businessOutboxService.append("finance_withdrawal", withdrawal.getId(), DistMessageNotifyService.EVENT_BACKEND_SCENE_PUBLISH,
            "withdrawal-backend-publish:" + auditId, Map.of("sceneCode", "withdrawal", "outId", auditId,
                "templateParams", Map.of("withdrawalNo", withdrawal.getWithdrawalNo(), "applicantName",
                    withdrawal.getApplicantName() == null ? "-" : withdrawal.getApplicantName(), "amount", amount)));
        String personalId = "withdrawal-submitted:" + withdrawal.getId();
        businessOutboxService.append("finance_withdrawal_personal", withdrawal.getId(), DistMessageNotifyService.EVENT_PERSONAL_SCENE_PUBLISH,
            "withdrawal-personal:" + personalId, Map.of("sceneCode", "withdrawal", "receiverUserId", withdrawal.getApplicantUserId(),
                "outId", personalId, "title", "提现申请已提交", "content", "您的提现申请 " + withdrawal.getWithdrawalNo()
                    + " 已提交，金额 " + amount + " 元，请等待财务审核。"));
    }

    /** 仅返回区域分红来源的记录，个人推广奖励、门店和业务员提现不会进入此列表。 */
    public Page<MonthlyDividendWithdrawalRecordVO> listWithdrawalHistory(Long agentId, String statusGroup,
                                                                            Integer pageNum, Integer pageSize) {
        requireRegionalAgent(agentId);
        String normalizedStatus = normalizeStatusGroup(statusGroup);
        int current = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int size = pageSize == null ? 20 : Math.min(Math.max(pageSize, 1), 100);
        IPage<DistFinanceWithdrawal> page = withdrawalMapper.selectMonthlyDividendWithdrawalPage(
            new Page<>(current, size), agentId, normalizedStatus);
        Page<MonthlyDividendWithdrawalRecordVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(this::toRecord).toList());
        payoutHistory.enrich(page.getRecords(), result.getRecords());
        return result;
    }

    private DistUser requireRegionalAgent(Long agentId) {
        DistUser agent = agentId == null ? null : distUserMapper.selectById(agentId);
        if (agent == null || Boolean.TRUE.equals(agent.getStatus()) || !REGIONAL_AGENT_ROLES.contains(agent.getRoleType())) {
            throw new ServiceException("仅启用的省、市、区县代理可申请月度分红提现");
        }
        return agent;
    }

    private boolean hasPendingWithdrawal(Long agentId) {
        Page<DistFinanceWithdrawal> page = new Page<>(1, 1, false);
        return !withdrawalMapper.selectMonthlyDividendWithdrawalPage(page, agentId, "processing").getRecords().isEmpty();
    }

    /**
     * 钱包不保存可被人工改写的余额：每次由有效月度分红台账减去 reserved/paid 分配明细计算。
     * released 分配不再扣除余额；为兼容历史全额提现单，缺失 item 时回退 ledger.withdrawal_id。
     */
    private WalletAmounts calculateWalletAmounts(Long agentId) {
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, agentId)
            .eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_MONTHLY_DIVIDEND)
            .in(DistFinanceLedger::getLedgerStatus, LEDGER_STATUS_SETTLED, LEDGER_STATUS_WITHDRAWING, "withdrawn")
            .gt(DistFinanceLedger::getAmountCents, 0)).stream()
            .filter(item -> Set.of(LEDGER_STATUS_SETTLED, LEDGER_STATUS_WITHDRAWING, "withdrawn").contains(item.getLedgerStatus()))
            .toList();
        if (ledgers.isEmpty()) {
            return new WalletAmounts(0L, 0L, 0L, 0L);
        }
        long total = ledgers.stream().mapToLong(item -> amount(item.getAmountCents())).sum();
        List<Long> ledgerIds = ledgers.stream().map(DistFinanceLedger::getId).toList();
        List<DistFinanceWithdrawalItem> items = withdrawalItemMapper.selectList(
            new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
                .in(DistFinanceWithdrawalItem::getLedgerId, ledgerIds));
        Map<Long, Long> reserved = new HashMap<>();
        Map<Long, Long> paid = new HashMap<>();
        Set<Long> itemLedgerIds = new java.util.HashSet<>();
        for (DistFinanceWithdrawalItem item : items) {
            itemLedgerIds.add(item.getLedgerId());
            if ("reserved".equals(item.getAllocationStatus())) {
                reserved.merge(item.getLedgerId(), amount(item.getAllocatedAmountCents()), Long::sum);
            } else if ("paid".equals(item.getAllocationStatus())) {
                paid.merge(item.getLedgerId(), amount(item.getAllocatedAmountCents()), Long::sum);
            }
        }
        // 旧环境的全额提现单没有分配明细时，按照提现单状态补齐占用，避免历史余额被重新算回。
        Map<Long, DistFinanceWithdrawal> legacyWithdrawals = loadLegacyWithdrawals(ledgers, itemLedgerIds);
        long withdrawing = reserved.values().stream().mapToLong(Long::longValue).sum();
        long withdrawn = paid.values().stream().mapToLong(Long::longValue).sum();
        for (DistFinanceLedger ledger : ledgers) {
            if (itemLedgerIds.contains(ledger.getId()) || ledger.getWithdrawalId() == null) {
                continue;
            }
            DistFinanceWithdrawal withdrawal = legacyWithdrawals.get(ledger.getWithdrawalId());
            if (withdrawal == null) {
                continue;
            }
            if ("pending".equals(withdrawal.getAuditStatus()) || "approved".equals(withdrawal.getAuditStatus())) {
                withdrawing += amount(ledger.getAmountCents());
            } else if ("paid".equals(withdrawal.getAuditStatus())) {
                withdrawn += amount(ledger.getAmountCents());
            }
        }
        long charged = teamDividendRecoveryService == null ? 0L : teamDividendRecoveryService.charged(agentId);
        return new WalletAmounts(total, Math.max(0L, total - withdrawing - withdrawn - charged), withdrawing, withdrawn);
    }

    private Map<Long, DistFinanceWithdrawal> loadLegacyWithdrawals(List<DistFinanceLedger> ledgers,
                                                                      Set<Long> itemLedgerIds) {
        List<Long> withdrawalIds = ledgers.stream()
            .filter(item -> !itemLedgerIds.contains(item.getId()) && item.getWithdrawalId() != null)
            .map(DistFinanceLedger::getWithdrawalId).distinct().toList();
        if (withdrawalIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, DistFinanceWithdrawal> result = new HashMap<>();
        withdrawalMapper.selectBatchIds(withdrawalIds).forEach(item -> result.put(item.getId(), item));
        return result;
    }

    private Map<Long, Long> occupiedAmounts(List<DistFinanceLedger> ledgers) {
        if (ledgers.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = ledgers.stream().map(DistFinanceLedger::getId).toList();
        Map<Long, Long> result = new HashMap<>();
        if (teamDividendRecoveryService != null) {
            teamDividendRecoveryService.charges(ids).forEach((id, cents) -> result.merge(id, cents, Long::sum));
        }
        withdrawalItemMapper.selectList(new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
                .in(DistFinanceWithdrawalItem::getLedgerId, ids)
                .in(DistFinanceWithdrawalItem::getAllocationStatus, OCCUPIED_ALLOCATION_STATUSES).last("FOR UPDATE"))
            .forEach(item -> result.merge(item.getLedgerId(), amount(item.getAllocatedAmountCents()), Long::sum));
        return result;
    }

    private void validateRequest(AppMonthlyDividendWithdrawalCreateDTO dto) {
        if (dto == null || dto.getAmountCents() == null || dto.getAmountCents() <= 0L) {
            throw new ServiceException("提现金额必须大于0");
        }
        if (dto.getAmountCents() > 1_000_000_000_000L) {
            throw new ServiceException("提现金额超出系统允许范围");
        }
        if (dto.getIdempotencyKey() == null || dto.getIdempotencyKey().trim().isEmpty()) {
            throw new ServiceException("提现幂等键不能为空");
        }
    }

    private long withdrawThreshold() {
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        return config == null ? 0L : amount(config.getWithdrawThresholdCents());
    }

    private DistFinanceWithdrawal findByRequest(Long agentId, String requestId) {
        return withdrawalMapper.selectOne(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, agentId)
            .eq(DistFinanceWithdrawal::getClientRequestId, requestId)
            .last("LIMIT 1"), false);
    }

    private DistFinanceWithdrawal requireSameRequest(DistFinanceWithdrawal existing, Long agentId, AppMonthlyDividendWithdrawalCreateDTO dto) {
        return withdrawalConsistency.requireSame(existing, agentId, dto.getAmountCents(), dto.getPayoutChannel(),
            dto.getBankCardId(), dto.getPayoutAccountId(), WithdrawalRequestConsistencyService.Wallet.MONTHLY_DIVIDEND);
    }

    private String normalizeStatusGroup(String statusGroup) {
        String normalized = statusGroup == null || statusGroup.isBlank() ? "all" : statusGroup.trim().toLowerCase();
        if (!HISTORY_STATUS_GROUPS.contains(normalized)) {
            throw new ServiceException("提现记录状态筛选不合法");
        }
        return normalized;
    }

    private MonthlyDividendWithdrawalResultVO toResult(DistFinanceWithdrawal withdrawal) {
        return MonthlyDividendWithdrawalResultVO.builder()
            .id(withdrawal.getId())
            .withdrawalNo(withdrawal.getWithdrawalNo())
            .applyAmountCents(withdrawal.getApplyAmountCents())
            .auditStatus(withdrawal.getAuditStatus())
            .payoutChannel(withdrawal.getPayoutChannel()).payoutStatus(withdrawal.getPayoutStatus())
            .build();
    }

    private MonthlyDividendWithdrawalRecordVO toRecord(DistFinanceWithdrawal withdrawal) {
        return MonthlyDividendWithdrawalRecordVO.builder()
            .id(withdrawal.getId())
            .withdrawalNo(withdrawal.getWithdrawalNo())
            .applyAmountCents(withdrawal.getApplyAmountCents())
            .auditStatus(withdrawal.getAuditStatus())
            .payoutChannel(withdrawal.getPayoutChannel()).payoutStatus(withdrawal.getPayoutStatus())
            .statusText(statusText(withdrawal.getAuditStatus()))
            .bankName(withdrawal.getBankName())
            .paymentChannel(withdrawal.getPaymentChannel())
            .auditRemark(withdrawal.getAuditRemark())
            .createTime(DateUtils.toLocalDateTime(withdrawal.getCreateTime()))
            .paidTime(withdrawal.getPaidTime())
            .build();
    }

    private String statusText(String status) {
        return switch (String.valueOf(status)) {
            case "pending" -> "待审核";
            case "approved" -> "待付款";
            case "paid" -> "已到账";
            case "rejected" -> "已驳回";
            case "cancelled" -> "已取消";
            default -> "处理中";
        };
    }

    private long amount(Long value) {
        return value == null ? 0L : value;
    }

    private record WalletAmounts(long totalSettledAmountCents, long availableAmountCents,
                                 long withdrawingAmountCents, long withdrawnAmountCents) { }

    /** 提交瞬间余额改变时返回最新余额，App 可以提示用户刷新而不会误以为申请已成功。 */
    public static class BalanceChangedException extends RuntimeException {
        private final long availableCents;

        public BalanceChangedException(long availableCents) {
            super("可提现余额已变化，请核对后重新提交");
            this.availableCents = availableCents;
        }

        public long getAvailableCents() {
            return availableCents;
        }
    }
}
