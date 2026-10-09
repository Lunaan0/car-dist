package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.server.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.server.entity.vo.SalesmanWithdrawalOverviewVO;
import com.ruoyi.server.entity.vo.SalesmanWithdrawalResultVO;
import com.ruoyi.server.entity.vo.FinanceWithdrawalVO;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import org.springframework.beans.BeanUtils;

/** App 业务员本人提现服务。 */
@Service
@RequiredArgsConstructor
public class SalesmanWithdrawalService {

    private static final String STATUS_SETTLED = "settled";
    private static final List<String> CASH_LEDGER_TYPES = List.of("commission", "delivery_service_fee");
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final IDistUserBankCardService bankCardService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistFinanceCenterService financeCenterService;
    private final SalesmanStoreAccessService salesmanStoreAccessService;
    @org.springframework.beans.factory.annotation.Autowired
    private FullWithdrawalRequestService fullWithdrawalRequests;
    @org.springframework.beans.factory.annotation.Autowired private MoneyPayoutHistoryService payoutHistory;

    public SalesmanWithdrawalOverviewVO getOverview(Long salesmanId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        long availableAmount = loadWithdrawableLedgers(salesmanId).stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value)
            .sum();
        long pendingCount = withdrawalMapper.selectCount(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, salesmanId)
            .in(DistFinanceWithdrawal::getAuditStatus, "pending", "approved"));
        Long threshold = deliveryRuleConfigService.getConfig().getWithdrawThresholdCents();
        return SalesmanWithdrawalOverviewVO.builder()
            .availableAmountCents(availableAmount)
            .withdrawThresholdCents(threshold == null ? 0L : threshold)
            .bankCard(bankCardService.getCurrentBankCard(salesmanId))
            .hasPendingWithdrawal(pendingCount > 0)
            .estimatedArrivalText("1-3个工作日")
            .build();
    }

    public SalesmanWithdrawalResultVO createWithdrawal(Long salesmanId) {
        return createWithdrawal(salesmanId, null);
    }

    public SalesmanWithdrawalResultVO createWithdrawal(Long salesmanId, String payoutChannel) {
        return createWithdrawal(salesmanId, payoutChannel, null);
    }

    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public SalesmanWithdrawalResultVO createWithdrawal(Long salesmanId, String payoutChannel, Long payoutAccountId) {
        return createWithdrawal(salesmanId, payoutChannel, payoutAccountId, null);
    }

    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public SalesmanWithdrawalResultVO createWithdrawal(Long salesmanId, String payoutChannel, Long payoutAccountId, String clientRequestId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        String requestKey = clientRequestId == null ? null : fullWithdrawalRequests.key(clientRequestId, null);
        var replay = requestKey == null ? null : fullWithdrawalRequests.replay(salesmanId, requestKey, payoutChannel, payoutAccountId, null);
        if (replay != null) return FullWithdrawalRequestService.result(replay);
        if (com.ruoyi.server.enums.WithdrawalPayoutChannel.fromValue(payoutChannel) == com.ruoyi.server.enums.WithdrawalPayoutChannel.BANK_TRANSFER
            && bankCardService.getCurrentBankCardEntity(salesmanId) == null) {
            throw new ServiceException("请先绑定提现银行卡");
        }
        // 并发双击提现按钮时，读-写非原子会产生孤儿提现单。此处先查是否存在处理中的提现单，
        // 配合 financeCenterService.createWithdrawal 内部的 CAS 兜底，给出明确提示而非"台账状态已变化"。
        long pendingCount = withdrawalMapper.selectCount(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, salesmanId)
            .in(DistFinanceWithdrawal::getAuditStatus, "pending", "approved"));
        if (pendingCount > 0) {
            throw new ServiceException("您已有一笔提现申请正在处理中，请等待审核完成后再发起");
        }
        List<DistFinanceLedger> ledgers = loadWithdrawableLedgers(salesmanId);
        if (ledgers.isEmpty()) {
            throw new ServiceException("当前没有可提现佣金");
        }
        long availableAmount = ledgers.stream().map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value).sum();
        Long configuredThreshold = deliveryRuleConfigService.getConfig().getWithdrawThresholdCents();
        long threshold = configuredThreshold == null ? 0L : configuredThreshold;
        if (availableAmount < threshold) {
            throw new ServiceException("当前可提现金额未达到最低提现门槛");
        }
        // 当前业务员端只支持全部提现，申请金额必须以服务端此刻查到的台账汇总为准。
        // 客户端不参与金额和台账 ID 的选择，既避免请求体绑定失败，也防止篡改或页面余额过期。
        FinanceWithdrawalCreateDTO dto = new FinanceWithdrawalCreateDTO();
        dto.setApplicantUserId(salesmanId);
        dto.setApplyAmountCents(availableAmount);
        dto.setLedgerIds(ledgers.stream().map(DistFinanceLedger::getId).toList());
        dto.setPayoutChannel(payoutChannel);
        dto.setPayoutAccountId(payoutAccountId);
        dto.setClientRequestId(requestKey);
        Long withdrawalId = financeCenterService.createWithdrawal(dto);
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(withdrawalId);
        return SalesmanWithdrawalResultVO.builder()
            .id(withdrawal.getId())
            .withdrawalNo(withdrawal.getWithdrawalNo())
            .applyAmountCents(withdrawal.getApplyAmountCents())
            .auditStatus(withdrawal.getAuditStatus())
            .payoutChannel(withdrawal.getPayoutChannel()).payoutStatus(withdrawal.getPayoutStatus())
            .build();
    }

    /**
     * 查询当前业务员本人的提现记录。接口只返回数据库原始状态和金额，状态文案、金额格式由 App 负责；
     * paymentChannel 与 paymentVoucherNo 直接透出，后续接入正式代付渠道时无需调整客户端字段。
     */
    public IPage<FinanceWithdrawalVO> listWithdrawals(Long salesmanId, Integer pageNum, Integer pageSize,
                                                       String auditStatus) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        int normalizedPageNum = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int normalizedPageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
        LambdaQueryWrapper<DistFinanceWithdrawal> query = new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, salesmanId)
            .eq(auditStatus != null && !auditStatus.isBlank(), DistFinanceWithdrawal::getAuditStatus, auditStatus)
            .orderByDesc(DistFinanceWithdrawal::getCreateTime);
        IPage<DistFinanceWithdrawal> page = withdrawalMapper.selectPage(new Page<>(normalizedPageNum, normalizedPageSize), query);
        var source = List.copyOf(page.getRecords());
        IPage<FinanceWithdrawalVO> result = page.convert(item -> {
                FinanceWithdrawalVO vo = new FinanceWithdrawalVO();
                BeanUtils.copyProperties(item, vo);
                return vo;
            });
        payoutHistory.enrich(source, result.getRecords());
        return result;
    }

    private List<DistFinanceLedger> loadWithdrawableLedgers(Long salesmanId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, salesmanId)
            .in(DistFinanceLedger::getLedgerType, CASH_LEDGER_TYPES)
            // 仅财务已核税并完成入账的 settled 台账可提现。
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLED)
            .isNull(DistFinanceLedger::getWithdrawalId)
            .orderByAsc(DistFinanceLedger::getId));
    }

}
