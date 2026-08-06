package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.dto.SalesmanWithdrawalCreateDTO;
import com.ruoyi.backend.entity.vo.SalesmanWithdrawalOverviewVO;
import com.ruoyi.backend.entity.vo.SalesmanWithdrawalResultVO;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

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

    public SalesmanWithdrawalResultVO createWithdrawal(Long salesmanId, SalesmanWithdrawalCreateDTO request) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        if (bankCardService.getCurrentBankCardEntity(salesmanId) == null) {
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
        /*
         * 财务台账是一笔业务一条且不能拆分。App 当前只支持把全部可提现台账一次提交，
         * 否则任意金额无法与提现单下的原始台账逐笔核对。
         */
        if (request.getApplyAmountCents() != availableAmount) {
            throw new ServiceException("提现金额必须等于当前全部可提现金额");
        }
        FinanceWithdrawalCreateDTO dto = new FinanceWithdrawalCreateDTO();
        dto.setApplicantUserId(salesmanId);
        dto.setApplyAmountCents(availableAmount);
        dto.setLedgerIds(ledgers.stream().map(DistFinanceLedger::getId).toList());
        Long withdrawalId = financeCenterService.createWithdrawal(dto);
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(withdrawalId);
        return SalesmanWithdrawalResultVO.builder()
            .id(withdrawal.getId())
            .withdrawalNo(withdrawal.getWithdrawalNo())
            .applyAmountCents(withdrawal.getApplyAmountCents())
            .auditStatus(withdrawal.getAuditStatus())
            .build();
    }

    private List<DistFinanceLedger> loadWithdrawableLedgers(Long salesmanId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, salesmanId)
            .in(DistFinanceLedger::getLedgerType, CASH_LEDGER_TYPES)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLED)
            .isNull(DistFinanceLedger::getWithdrawalId)
            .orderByAsc(DistFinanceLedger::getId));
    }

}
