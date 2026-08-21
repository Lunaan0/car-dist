package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.vo.MonthlyDividendWithdrawalOverviewVO;
import com.ruoyi.backend.entity.vo.MonthlyDividendWithdrawalResultVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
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
    private static final String LEDGER_TYPE_MONTHLY_DIVIDEND = "monthly_dividend";
    private static final String LEDGER_STATUS_SETTLED = "settled";
    private static final Set<DistUserRoleType> REGIONAL_AGENT_ROLES = Set.of(
        DistUserRoleType.PROVINCE_AGENT, DistUserRoleType.CITY_AGENT, DistUserRoleType.DISTRICT_AGENT);

    private final DistUserMapper distUserMapper;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final IDistUserBankCardService bankCardService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistFinanceCenterService financeCenterService;

    public MonthlyDividendWithdrawalOverviewVO getOverview(Long agentId) {
        requireRegionalAgent(agentId);
        long availableAmount = loadWithdrawableLedgers(agentId).stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(amount -> amount == null ? 0L : amount)
            .sum();
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        Long threshold = config == null ? 0L : config.getWithdrawThresholdCents();
        return MonthlyDividendWithdrawalOverviewVO.builder()
            .availableAmountCents(availableAmount)
            .withdrawThresholdCents(threshold == null ? 0L : threshold)
            .bankCard(bankCardService.getCurrentBankCard(agentId))
            .hasPendingWithdrawal(hasPendingWithdrawal(agentId))
            .build();
    }

    public MonthlyDividendWithdrawalResultVO createWithdrawal(Long agentId) {
        requireRegionalAgent(agentId);
        if (bankCardService.getCurrentBankCardEntity(agentId) == null) {
            throw new ServiceException("请先绑定提现银行卡");
        }
        if (hasPendingWithdrawal(agentId)) {
            throw new ServiceException("您已有一笔提现申请正在处理中，请等待审核完成后再发起");
        }
        List<DistFinanceLedger> ledgers = loadWithdrawableLedgers(agentId);
        if (ledgers.isEmpty()) {
            throw new ServiceException("当前没有可提现月度分红");
        }
        long availableAmount = ledgers.stream().map(DistFinanceLedger::getAmountCents)
            .mapToLong(amount -> amount == null ? 0L : amount).sum();
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        long threshold = config == null || config.getWithdrawThresholdCents() == null
            ? 0L : config.getWithdrawThresholdCents();
        if (availableAmount < threshold) {
            throw new ServiceException("当前可提现金额未达到最低提现门槛");
        }
        FinanceWithdrawalCreateDTO dto = new FinanceWithdrawalCreateDTO();
        dto.setApplicantUserId(agentId);
        dto.setApplyAmountCents(availableAmount);
        dto.setLedgerIds(ledgers.stream().map(DistFinanceLedger::getId).toList());
        dto.setRemark("区域代理月度分红提现申请");
        Long withdrawalId = financeCenterService.createWithdrawal(dto);
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(withdrawalId);
        return MonthlyDividendWithdrawalResultVO.builder()
            .id(withdrawal.getId())
            .withdrawalNo(withdrawal.getWithdrawalNo())
            .applyAmountCents(withdrawal.getApplyAmountCents())
            .auditStatus(withdrawal.getAuditStatus())
            .build();
    }

    private DistUser requireRegionalAgent(Long agentId) {
        DistUser agent = agentId == null ? null : distUserMapper.selectById(agentId);
        if (agent == null || Boolean.TRUE.equals(agent.getStatus()) || !REGIONAL_AGENT_ROLES.contains(agent.getRoleType())) {
            throw new ServiceException("仅启用的省、市、区县代理可申请月度分红提现");
        }
        return agent;
    }

    private boolean hasPendingWithdrawal(Long agentId) {
        return withdrawalMapper.selectCount(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, agentId)
            .in(DistFinanceWithdrawal::getAuditStatus, "pending", "approved")) > 0;
    }

    private List<DistFinanceLedger> loadWithdrawableLedgers(Long agentId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, agentId)
            .eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_MONTHLY_DIVIDEND)
            .eq(DistFinanceLedger::getLedgerStatus, LEDGER_STATUS_SETTLED)
            .isNull(DistFinanceLedger::getWithdrawalId)
            .orderByAsc(DistFinanceLedger::getId));
    }
}
