package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.CommissionBusinessRuleDTO;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 新车订单业务员预发提成处理。
 *
 * <p>业务员的 2000 元下单提成不参与交付后的常规六级分佣，使用独立来源类型落入财务台账。
 * 这样客户取消订单时可以精确定位并冲正这一笔预发金额，既不影响后续交付分佣，也不会依赖
 * 已变更的组织关系或佣金配置重新计算历史订单。</p>
 */
@Service
@RequiredArgsConstructor
public class OrderPrepaidCommissionService {

    private static final String LEDGER_TYPE_COMMISSION = "commission";
    private static final String BUSINESS_TYPE_NEW_CAR = "new_car";
    /** 该来源值必须不超过现有台账 source_type VARCHAR(32) 的字段长度。 */
    private static final String SOURCE_TYPE = "car_order_salesman_reward";
    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_REVERSED = "reversed";

    private final DistFinanceLedgerMapper ledgerMapper;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    @org.springframework.beans.factory.annotation.Autowired private MoneySourceEnvironmentService moneySourceEnvironment;

    /**
     * 为订单代理链中的业务员创建下单奖励台账。
     *
     * <p>台账的唯一索引以来源类型、订单和受益人为边界。重复提交订单创建事务或重放消息时，
     * 只会保留同一笔预发台账，不会重复给业务员增加收益。</p>
     */
    public void creditSalesmanPrepaidCommission(CarOrder order, List<DistUser> chain) {
        DistUser salesman = findSalesman(chain);
        if (order == null || order.getId() == null || salesman == null) {
            return;
        }
        long rewardCents = resolveSalesmanOrderRewardCents();
        if (rewardCents <= 0) {
            return;
        }
        DistFinanceLedger existing = findLedger(order.getId(), salesman.getId());
        if (existing != null) {
            return;
        }

        DistFinanceLedger ledger = new DistFinanceLedger();
        ledger.setLedgerNo("FL" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        // 幂等键必须显式设置：dist_finance_ledger.idempotency_key 为 NOT NULL，
        // 缺失在 MySQL 严格模式下会抛 error 1364（不会被 DuplicateKeyException 捕获），
        // 在非严格模式下会被置为空串，导致第二笔起所有预发提成都被唯一键冲突吞掉。
        ledger.setIdempotencyKey(SOURCE_TYPE + ":" + order.getId() + ":" + salesman.getId());
        ledger.setLedgerType(LEDGER_TYPE_COMMISSION);
        ledger.setBusinessType(BUSINESS_TYPE_NEW_CAR);
        ledger.setSourceType(SOURCE_TYPE);
        ledger.setSourceId(order.getId());
        moneySourceEnvironment.stampNew(ledger);
        ledger.setSourceNo(order.getOrderNo());
        ledger.setBeneficiaryUserId(salesman.getId());
        ledger.setBeneficiaryName(displayName(salesman));
        ledger.setStoreId(salesman.getStoreId());
        // 下单奖励在交付前冻结，防止客户仍可取消订单时被结算或提现。
        ledger.setAmountCents(rewardCents);
        ledger.setLedgerStatus(STATUS_PENDING);
        ledger.setOccurredTime(LocalDateTime.now());
        ledger.setAvailableTime(null);
        ledger.setSnapshotJson("{\"roleLevel\":1,\"salesmanOrderRewardCents\":" + rewardCents + "}");
        ledger.setRemark("客户下单预发业务员提成");
        ledger.setCreateBy("order-create");
        try {
            ledgerMapper.insert(ledger);
        } catch (DuplicateKeyException ignored) {
            // 并发重复请求由数据库唯一索引裁决，另一事务已经成功创建同一笔台账。
        }
    }

    /**
     * 车辆已交付后释放冻结的下单奖励。交付后的订单不能再由客户取消，故此时才允许进入结算。
     */
    public void releaseSalesmanPrepaidCommission(Long orderId, String operator) {
        List<DistFinanceLedger> ledgers = findLedgers(orderId);
        for (DistFinanceLedger ledger : ledgers) {
            moneySourceEnvironment.refreshUnknown(ledger);
            if (STATUS_REVERSED.equals(ledger.getLedgerStatus()) || STATUS_AVAILABLE.equals(ledger.getLedgerStatus())) {
                continue;
            }
            int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getId, ledger.getId())
                .eq(DistFinanceLedger::getLedgerStatus, STATUS_PENDING)
                .set(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
                .set(DistFinanceLedger::getAvailableTime, LocalDateTime.now())
                .set(DistFinanceLedger::getUpdateBy, operator));
            if (updated != 1) {
                throw new ServiceException("订单下单奖励状态已变化，不能释放结算");
            }
        }
    }

    /**
     * 冲正订单已预发的业务员提成。
     *
     * <p>尚未进入结算或提现流程的预发台账（pending/available）直接置为 reversed。
     * 已进入结算或提现流程（settling/settled/withdrawing/withdrawn）的台账不能自动冲正，
     * 但也不应阻断客户取消订单：改为在 remark 中记录“待财务冲正”标记，由后台财务
     * 根据该标记人工处理退款回收，避免订单卡在“已退款但无法取消”的中间状态。</p>
     */
    public void reverseSalesmanPrepaidCommission(Long orderId, String cancelReason, String operator) {
        List<DistFinanceLedger> ledgers = findLedgers(orderId);
        for (DistFinanceLedger ledger : ledgers) {
            if (STATUS_REVERSED.equals(ledger.getLedgerStatus())) {
                continue;
            }
            if (STATUS_PENDING.equals(ledger.getLedgerStatus()) || STATUS_AVAILABLE.equals(ledger.getLedgerStatus())) {
                int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, ledger.getId())
                    .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE)
                    .set(DistFinanceLedger::getLedgerStatus, STATUS_REVERSED)
                    .set(DistFinanceLedger::getReversalReason, cancelReason)
                    .set(DistFinanceLedger::getReversedBy, operator)
                    .set(DistFinanceLedger::getReversedTime, LocalDateTime.now()));
                if (updated != 1) {
                    throw new ServiceException("订单预发提成状态已变化，请刷新后重试");
                }
            } else {
                // 台账已进入结算/提现流程，不能自动冲正，但记录待冲正标记，不阻断订单取消。
                // 财务需根据该标记在结算/提现审核环节人工扣回相应款项。
                String pendingMark = "待财务冲正：订单已取消(" + cancelReason + ")，操作人:" + operator;
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, ledger.getId())
                    .set(DistFinanceLedger::getRemark, pendingMark)
                    .set(DistFinanceLedger::getUpdateBy, operator));
            }
        }
    }

    private List<DistFinanceLedger> findLedgers(Long orderId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION)
            .eq(DistFinanceLedger::getSourceType, SOURCE_TYPE)
            .eq(DistFinanceLedger::getSourceId, orderId));
    }

    /** 现金退款前使用当前读冲回未结算奖励；已结算或冻结必须先走财务处置，不能只留备注。 */
    public void reverseUnsettledCommissionForCancellation(Long orderId,String reason,String operator) {
        var ledgers=ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSourceId,orderId)
            .in(DistFinanceLedger::getSourceType,"car_order_salesman_reward","car_order_commission","car_order_service_fee")
            .orderByAsc(DistFinanceLedger::getId).last("FOR UPDATE"));
        for(var ledger:ledgers) {
            if(STATUS_REVERSED.equals(ledger.getLedgerStatus())) continue;
            if(!List.of(STATUS_PENDING,STATUS_AVAILABLE).contains(String.valueOf(ledger.getLedgerStatus()))
                || ledger.getWithdrawalId()!=null || ledger.getSettlementId()!=null) throw new ServiceException("订单收益已结算或进入提现，请先完成财务冲正");
            if(ledgerMapper.update(null,new LambdaUpdateWrapper<DistFinanceLedger>().eq(DistFinanceLedger::getId,ledger.getId())
                .in(DistFinanceLedger::getLedgerStatus,STATUS_PENDING,STATUS_AVAILABLE)
                .isNull(DistFinanceLedger::getWithdrawalId).isNull(DistFinanceLedger::getSettlementId)
                .set(DistFinanceLedger::getLedgerStatus,STATUS_REVERSED).set(DistFinanceLedger::getReversalReason,reason)
                .set(DistFinanceLedger::getReversedBy,operator).set(DistFinanceLedger::getReversedTime,LocalDateTime.now()))!=1) throw new ServiceException("订单收益状态已变化");
        }
    }

    private long resolveSalesmanOrderRewardCents() {
        return deliveryRuleConfigService.getConfig().getBusinessRules().stream()
            .filter(rule -> BUSINESS_TYPE_NEW_CAR.equals(rule.getBusinessType()))
            .filter(rule -> Boolean.TRUE.equals(rule.getEnabled()))
            .map(CommissionBusinessRuleDTO::getSalesmanOrderRewardCents)
            .filter(amount -> amount != null && amount > 0)
            .findFirst()
            .orElse(0L);
    }

    private DistFinanceLedger findLedger(Long orderId, Long salesmanId) {
        return ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION)
            .eq(DistFinanceLedger::getSourceType, SOURCE_TYPE)
            .eq(DistFinanceLedger::getSourceId, orderId)
            .eq(DistFinanceLedger::getBeneficiaryUserId, salesmanId)
            .last("LIMIT 1"), false);
    }

    private DistUser findSalesman(List<DistUser> chain) {
        if (chain == null) {
            return null;
        }
        return chain.stream()
            .filter(user -> DistUserLevel.SALESMAN.equals(user.getLevel()))
            .findFirst()
            .orElse(null);
    }

    private String displayName(DistUser user) {
        return user.getRealName() == null || user.getRealName().isBlank() ? user.getUsername() : user.getRealName();
    }
}
