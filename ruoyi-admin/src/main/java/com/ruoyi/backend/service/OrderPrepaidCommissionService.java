package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.CommissionBusinessRuleDTO;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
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
        ledger.setLedgerType(LEDGER_TYPE_COMMISSION);
        ledger.setBusinessType(BUSINESS_TYPE_NEW_CAR);
        ledger.setSourceType(SOURCE_TYPE);
        ledger.setSourceId(order.getId());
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
     * <p>仅允许冲正尚未进入结算或提现流程的预发台账。结算后的付款已进入人工财务流程，
     * 此处拒绝取消而不是悄悄修改历史金额，确保客户取消不会绕过既有的资金审计边界。</p>
     */
    public void reverseSalesmanPrepaidCommission(Long orderId, String cancelReason, String operator) {
        List<DistFinanceLedger> ledgers = findLedgers(orderId);
        for (DistFinanceLedger ledger : ledgers) {
            if (STATUS_REVERSED.equals(ledger.getLedgerStatus())) {
                continue;
            }
            if (!STATUS_AVAILABLE.equals(ledger.getLedgerStatus()) && !STATUS_PENDING.equals(ledger.getLedgerStatus())) {
                throw new ServiceException("订单预发提成已进入结算或提现流程，不能自动取消，请先由财务完成冲正");
            }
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
        }
    }

    private List<DistFinanceLedger> findLedgers(Long orderId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION)
            .eq(DistFinanceLedger::getSourceType, SOURCE_TYPE)
            .eq(DistFinanceLedger::getSourceId, orderId));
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
