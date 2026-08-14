package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.domain.DistFinanceSettlement;
import com.ruoyi.backend.entity.domain.DistMessageNotifyLog;
import com.ruoyi.backend.entity.domain.DistSalesLead;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistMessageNotifyLogMapper;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * 业务员个人通知的统一编排入口。
 *
 * <p>业务主流程只负责在状态实际变更成功后报告业务事实，本服务集中负责收件人资格、
 * 个人开关、模板参数和幂等控制。通知是辅助触达能力，任何异常都只记录日志，不能回滚
 * 已经成功的订单、线索、售后或财务状态。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SalesmanBusinessNotificationService {

    public static final String EVENT_COMMISSION_SETTLEMENT_CONFIRMED = "COMMISSION_SETTLEMENT_CONFIRMED";
    public static final String EVENT_COMMISSION_SETTLEMENT_PAID = "COMMISSION_SETTLEMENT_PAID";

    private static final String SCENE_ORDER = "order";
    private static final String SCENE_LEAD = "lead";
    private static final String SCENE_AFTER_SALE = "after_sale";
    private static final String SCENE_INSURANCE_RENEWAL = "insurance_renewal";
    private static final String SCENE_COMMISSION = "commission";
    private static final String SCENE_PERFORMANCE = "performance";
    private static final String SCENE_SYSTEM_ANNOUNCEMENT = "system_announcement";
    private static final String SCENE_BENEFIT = "benefit";

    private final DistMessageNotifyService messageNotifyService;
    private final IDistUserReminderSettingService reminderSettingService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final SalesmanStoreAccessService salesmanStoreAccessService;
    private final DistMessageNotifyLogMapper notifyLogMapper;

    public void notifyOrderPaid(CarOrder order, DistUser customer) {
        if (order == null) {
            return;
        }
        dispatchAfterCommit(SCENE_ORDER, order.getReferrerUserId(), "order-paid:" + order.getId(), Map.of(
            "orderNo", text(order.getOrderNo()),
            "customerName", customerName(customer),
            "orderStatus", "已完成支付"
        ));
        notifyStoreManagers(SCENE_ORDER, order.getStoreId(), "order-paid:" + order.getId(), Map.of(
            "orderNo", text(order.getOrderNo()), "customerName", customerName(customer), "orderStatus", "已完成支付"
        ));
    }

    public void notifyOrderDelivered(CarOrder order, DistUser customer) {
        if (order == null) {
            return;
        }
        dispatchAfterCommit(SCENE_ORDER, order.getReferrerUserId(), "order-delivered:" + order.getId(), Map.of(
            "orderNo", text(order.getOrderNo()),
            "customerName", customerName(customer),
            "orderStatus", "已完成交付"
        ));
        notifyStoreManagers(SCENE_ORDER, order.getStoreId(), "order-delivered:" + order.getId(), Map.of(
            "orderNo", text(order.getOrderNo()), "customerName", customerName(customer), "orderStatus", "已完成交付"
        ));
    }

    public void notifyLeadAssigned(DistSalesLead lead) {
        if (lead == null || lead.getAssignedSalesmanId() == null) {
            return;
        }
        dispatchAfterCommit(SCENE_LEAD, lead.getAssignedSalesmanId(),
            "lead-assigned:" + lead.getId() + ":" + lead.getAssignedSalesmanId(), Map.of(
                "customerName", text(lead.getCustomerName()),
                "carModelName", text(lead.getDesiredCarModelName())
            ));
        notifyStoreManagers(SCENE_LEAD, lead.getStoreId(), "lead-assigned:" + lead.getId(), Map.of(
            "customerName", text(lead.getCustomerName()),
            "carModelName", text(lead.getDesiredCarModelName())
        ));
    }

    public void notifyAfterSaleCreated(DistAfterSaleCase afterSaleCase, CarOrder order, DistUser customer) {
        if (afterSaleCase == null || order == null) {
            return;
        }
        dispatchAfterCommit(SCENE_AFTER_SALE, order.getReferrerUserId(), "after-sale-created:" + afterSaleCase.getId(), Map.of(
            "serviceNo", text(afterSaleCase.getCaseNo()),
            "customerName", customerName(customer),
            "caseTitle", text(afterSaleCase.getTitle())
        ));
        notifyStoreManagers(SCENE_AFTER_SALE, order.getStoreId(), "after-sale-created:" + afterSaleCase.getId(), Map.of(
            "serviceNo", text(afterSaleCase.getCaseNo()), "customerName", customerName(customer), "caseTitle", text(afterSaleCase.getTitle())
        ));
    }

    /**
     * 向已通过资格校验的单个店长发送续保提醒。
     *
     * <p>续保扫描服务在 Outbox 消费时完成保单有效性、已交付订单、门店归属、用户开关和时间窗口校验；
     * 此处只负责按稳定业务键派发，避免重新查询全部门店人员而导致配置变更时误发。</p>
     */
    public void notifyInsuranceRenewalDue(CarOrder order, CarInsurancePolicy policy,
                                          DistUser manager, int daysUntilExpiry, int daysBefore) {
        if (order == null || policy == null || manager == null || manager.getId() == null
            || manager.getStoreId() == null || order.getStoreId() == null
            || !order.getStoreId().equals(manager.getStoreId()) || policy.getExpiryDate() == null) {
            return;
        }
        DistUser customer = order.getCustomerUserId() == null ? null : distUserService.getById(order.getCustomerUserId());
        String outId = "insurance-renewal:" + policy.getId() + ":" + manager.getId() + ":"
            + policy.getExpiryDate() + ":" + daysBefore;
        // 续保由 Outbox 消费。这里不能沿用普通业务通知的“记录后吞异常”语义，
        // 否则配置读取、日志/站内通知落库等暂时性故障会让 Outbox 仍被标记为已发布，
        // 后续不再重试，形成一条永久丢失的续保提醒。
        dispatchStoreManager(SCENE_INSURANCE_RENEWAL, manager, outId, Map.of(
            "orderNo", text(order.getOrderNo()),
            "customerName", customerName(customer),
            "expireDate", policy.getExpiryDate().toString(),
            "daysUntilExpiry", String.valueOf(daysUntilExpiry)
        ), true);
    }

    public void notifyCommissionPaid(DistFinanceSettlement settlement) {
        notifyCommissionSettlementChanged(settlement, "paid", "已完成付款", false);
    }

    /**
     * 结算单完成财务确认后，先向受益业务员同步“待付款”状态。
     *
     * <p>确认仅表示账务审核通过，不代表佣金已经到账；因此必须与付款完成通知使用不同的业务事件键和展示文案。
     * 这样既能让业务员及时获知审核结果，也不会在财务尚未付款时产生“已到账”的误导。</p>
     */
    public void notifyCommissionConfirmed(DistFinanceSettlement settlement) {
        notifyCommissionSettlementChanged(settlement, "confirmed", "已确认，待付款", false);
    }

    /**
     * Outbox 消费入口。消费时使用事件快照而不是重新读取结算单，避免确认事件在付款事件之后消费时被错误显示为“已付款”。
     */
    public void notifyCommissionSettlementEvent(String eventType, Long settlementId, Long beneficiaryUserId,
                                                 String settlementNo, Long amountCents) {
        DistFinanceSettlement settlement = new DistFinanceSettlement();
        settlement.setId(settlementId);
        settlement.setBeneficiaryUserId(beneficiaryUserId);
        settlement.setSettlementNo(settlementNo);
        settlement.setTotalAmountCents(amountCents);
        if (EVENT_COMMISSION_SETTLEMENT_CONFIRMED.equals(eventType)) {
            notifyCommissionSettlementChanged(settlement, "confirmed", "已确认，待付款", true);
        } else if (EVENT_COMMISSION_SETTLEMENT_PAID.equals(eventType)) {
            notifyCommissionSettlementChanged(settlement, "paid", "已完成付款", true);
        } else {
            throw new ServiceException("未知的佣金结算通知事件: " + eventType);
        }
    }

    /**
     * 佣金结算的状态通知统一从这里派发。结算确认与付款登记属于同一张结算单的两个独立业务事实，
     * 事件键必须包含状态，以便各自可达一次，同时能够抵御同一操作的重复提交或事务重试。
     */
    private void notifyCommissionSettlementChanged(DistFinanceSettlement settlement, String eventType,
                                                    String settlementStatus, boolean propagateFailure) {
        if (settlement == null) {
            return;
        }
        dispatchAfterCommit(SCENE_COMMISSION, settlement.getBeneficiaryUserId(),
            "commission-settlement-" + eventType + ":" + settlement.getId() + ":" + settlement.getBeneficiaryUserId(), Map.of(
                "settlementNo", text(settlement.getSettlementNo()),
                "amount", amountYuan(settlement.getTotalAmountCents()),
                "settlementStatus", settlementStatus
        ), propagateFailure);
        DistUser beneficiary = settlement.getBeneficiaryUserId() == null
            ? null : distUserService.getById(settlement.getBeneficiaryUserId());
        notifyStoreManagers(SCENE_COMMISSION, beneficiary == null ? null : beneficiary.getStoreId(),
            "commission-settlement-" + eventType + ":" + settlement.getId() + ":" + settlement.getBeneficiaryUserId(), Map.of(
                "settlementNo", text(settlement.getSettlementNo()),
                "amount", amountYuan(settlement.getTotalAmountCents()),
                "settlementStatus", settlementStatus
            ));
    }

    public void notifyBenefitGranted(DistEquityGrant grant) {
        notifyBenefitChanged(grant, "granted");
    }

    /**
     * 权益台账每次对外可见的状态变化都使用独立事件键，避免首次发放的幂等记录吞掉后续更新或作废通知。
     */
    public void notifyBenefitChanged(DistEquityGrant grant, String eventType) {
        if (grant == null) {
            return;
        }
        String normalizedEventType = StringUtils.isEmpty(eventType) ? "changed" : eventType;
        // 同一条权益可被多次编辑；持久化更新时间让每次成功修改都具备独立事件键，
        // 同一事务的重试仍会命中相同键并由唯一约束去重。
        String eventVersion = grant.getUpdateTime() == null ? "initial" : String.valueOf(grant.getUpdateTime().getTime());
        String outId = "benefit-" + normalizedEventType + ":" + grant.getId() + ":" + eventVersion;
        dispatchAfterCommit(SCENE_BENEFIT, grant.getTargetUserId(), outId, Map.of(
            "benefitName", "股权期权权益"
        ));
        notifyStoreManagers(SCENE_BENEFIT, grant.getStoreId(), outId, Map.of(
            "benefitName", "股权期权权益"
        ));
    }

    /** 每日业绩任务按业务员、统计日期生成稳定幂等键，同一天重复执行不会重复触达。 */
    public void notifyPerformanceGenerated(Long salesmanId, String period, Long amountCents) {
        if (salesmanId == null || StringUtils.isEmpty(period)) {
            return;
        }
        dispatchAfterCommit(SCENE_PERFORMANCE, salesmanId,
            "performance-daily:" + period + ":" + salesmanId, Map.of(
                "period", period,
                "amount", amountYuan(amountCents)
            ));
        DistUser salesman = distUserService.getById(salesmanId);
        notifyStoreManagers(SCENE_PERFORMANCE, salesman == null ? null : salesman.getStoreId(),
            "performance-daily:" + period + ":" + salesmanId, Map.of(
                "period", period,
                "amount", amountYuan(amountCents)
            ));
    }

    /**
     * 系统公告面向全部有效业务员发送。每位收件人使用同一个公告业务键，并由“场景 + 收件人 + 业务键”约束去重。
     * 单个业务员发送失败只记录日志，不能中断其他收件人的派发。
     */
    public void notifySystemAnnouncement(Long noticeId, String noticeTitle) {
        if (noticeId == null || StringUtils.isEmpty(noticeTitle)) {
            return;
        }
        List<DistUser> salesmen = distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getRoleType, DistUserRoleType.SALESMAN)
            .eq(DistUser::getStatus, false)
            .and(wrapper -> wrapper.isNull(DistUser::getJobStatus)
                .or().eq(DistUser::getJobStatus, "")
                .or().eq(DistUser::getJobStatus, "active")));
        for (DistUser salesman : salesmen) {
            dispatchAfterCommit(SCENE_SYSTEM_ANNOUNCEMENT, salesman.getId(),
                "system-notice:" + noticeId, Map.of("noticeTitle", noticeTitle));
        }
        notifyAllStoreManagers(SCENE_SYSTEM_ANNOUNCEMENT, "system-notice:" + noticeId,
            Map.of("noticeTitle", noticeTitle));
    }

    /**
     * 主业务通常处于事务中，通知必须等主事务提交成功后再执行，防止业务回滚后通知中心仍出现无效消息。
     * 非事务调用（定时任务、公告发布入口）直接执行，保持调用行为可预期。
     */
    private void dispatchAfterCommit(String sceneCode, Long receiverUserId, String outId,
                                      Map<String, String> templateParams) {
        dispatchAfterCommit(sceneCode, receiverUserId, outId, templateParams, false);
    }

    private void dispatchAfterCommit(String sceneCode, Long receiverUserId, String outId,
                                     Map<String, String> templateParams, boolean propagateFailure) {
        Runnable action = () -> dispatch(sceneCode, receiverUserId, outId, templateParams, propagateFailure);
        if (!TransactionSynchronizationManager.isSynchronizationActive()
            || !TransactionSynchronizationManager.isActualTransactionActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private void dispatch(String sceneCode, Long receiverUserId, String outId, Map<String, String> templateParams,
                          boolean propagateFailure) {
        try {
            DistUser salesman = salesmanStoreAccessService.findActiveSalesmanStore(receiverUserId);
            if (salesman == null || salesman.getRoleType() != DistUserRoleType.SALESMAN) {
                return;
            }
            if (!reminderSettingService.isSalesmanNotificationEnabled(salesman.getId(), sceneCode)) {
                return;
            }
            DistMessageNotifyDispatchDTO dto = new DistMessageNotifyDispatchDTO();
            dto.setSceneCode(sceneCode);
            dto.setReceiverUserId(salesman.getId());
            dto.setOutId(outId);
            dto.setAppPushTemplateParams(templateParams);
            dto.setSmsTemplateParams(templateParams);
            dto.setWechatData(templateParams);
            messageNotifyService.dispatchSceneNotification(dto);
        } catch (Exception exception) {
            // 通知失败不能破坏主业务；错误日志保留场景、收件人与业务幂等键供后续补发排查。
            log.error("业务员个人通知派发失败，sceneCode={}, receiverUserId={}, outId={}",
                sceneCode, receiverUserId, outId, exception);
            if (propagateFailure) {
                throw new ServiceException("业务员通知派发失败，请稍后重试")
                    .setDetailMessage(exception.getMessage());
            }
        }
    }

    /**
     * 门店通知与业务员通知共用同一条派发链路，但接收人按门店绑定的有效店长解析。
     * 事务提交后执行并使用相同 outId，保证业务重试不会重复生成门店消息。
     */
    private void notifyStoreManagers(String sceneCode, Long storeId, String outId,
                                     Map<String, String> templateParams) {
        if (storeId == null) {
            return;
        }
        dispatchAfterCommit(() -> {
            List<DistUser> managers = distUserService.list(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getStoreId, storeId)
                .eq(DistUser::getRoleType, DistUserRoleType.STORE)
                .eq(DistUser::getStatus, false)
                .and(wrapper -> wrapper.isNull(DistUser::getJobStatus)
                    .or().eq(DistUser::getJobStatus, "")
                    .or().eq(DistUser::getJobStatus, "active")));
            for (DistUser manager : managers) {
                if (manager.getId() != null) {
                    dispatchStoreManager(sceneCode, manager, outId, templateParams);
                }
            }
        });
    }

    /**
     * 系统公告没有特定业务门店，需要广播给全部启用中的店长；每位店长仍以接收人维度幂等。
     */
    private void notifyAllStoreManagers(String sceneCode, String outId, Map<String, String> templateParams) {
        dispatchAfterCommit(() -> distUserService.list(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getRoleType, DistUserRoleType.STORE)
                .eq(DistUser::getStatus, false)
                .isNotNull(DistUser::getStoreId)
                .and(wrapper -> wrapper.isNull(DistUser::getJobStatus)
                    .or().eq(DistUser::getJobStatus, "")
                    .or().eq(DistUser::getJobStatus, "active")))
            .stream()
            // 后续 dispatchStoreManager 会再次检查门店仍可用，防止异步执行期间门店被停用。
            .filter(manager -> manager.getId() != null)
            .forEach(manager -> dispatchStoreManager(sceneCode, manager, outId, templateParams)));
    }

    private void dispatchStoreManager(String sceneCode, DistUser manager, String outId,
                                       Map<String, String> templateParams) {
        dispatchStoreManager(sceneCode, manager, outId, templateParams, false);
    }

    /**
     * 向单个店长派发通知。
     *
     * <p>普通业务通知不能反向影响主流程，因此保持仅记录异常；由 Outbox 驱动的续保通知
     * 则必须传播异常，交由 Outbox 的租约和退避策略重试。资格不满足、用户已关闭提醒、
     * 或已存在相同业务键的通知均是确定性跳过，不应触发重试。</p>
     */
    private void dispatchStoreManager(String sceneCode, DistUser manager, String outId,
                                      Map<String, String> templateParams, boolean propagateFailure) {
        if (manager.getStoreId() == null || !isActiveStoreManager(manager)) {
            return;
        }
        if (isAlreadyDispatched(sceneCode, manager.getId(), outId)) {
            return;
        }
        try {
            DistMessageNotifyDispatchDTO dto = new DistMessageNotifyDispatchDTO();
            dto.setSceneCode(sceneCode);
            dto.setReceiverUserId(manager.getId());
            dto.setOutId(outId);
            dto.setAppPushTemplateParams(templateParams);
            dto.setSmsTemplateParams(templateParams);
            dto.setWechatData(templateParams);
            messageNotifyService.dispatchSceneNotification(dto);
        } catch (Exception exception) {
            log.error("门店通知派发失败，sceneCode={}, receiverUserId={}, outId={}",
                sceneCode, manager.getId(), outId, exception);
            if (propagateFailure) {
                throw new ServiceException("门店续保通知派发失败，请稍后重试")
                    .setDetailMessage(exception.getMessage());
            }
        }
    }

    /** 门店端推送与读取接口使用同一份“账号启用、在职、门店启用”资格规则。 */
    private boolean isActiveStoreManager(DistUser manager) {
        if (Boolean.TRUE.equals(manager.getStatus())
            || (StringUtils.isNotEmpty(manager.getJobStatus()) && !"active".equals(manager.getJobStatus()))) {
            return false;
        }
        DistStore store = distStoreService.getById(manager.getStoreId());
        return store != null && "0".equals(store.getStatus());
    }

    private void dispatchAfterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()
            || !TransactionSynchronizationManager.isActualTransactionActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private boolean isAlreadyDispatched(String sceneCode, Long receiverUserId, String outId) {
        return notifyLogMapper.selectCount(new LambdaQueryWrapper<DistMessageNotifyLog>()
            .eq(DistMessageNotifyLog::getSceneCode, sceneCode)
            .eq(DistMessageNotifyLog::getReceiverUserId, receiverUserId)
            .eq(DistMessageNotifyLog::getOutId, outId)
            .last("LIMIT 1")) > 0;
    }

    private String customerName(DistUser customer) {
        if (customer == null) {
            return "客户";
        }
        return StringUtils.isNotEmpty(customer.getRealName()) ? customer.getRealName() : text(customer.getUsername());
    }

    private String amountYuan(Long amountCents) {
        long cents = amountCents == null ? 0L : amountCents;
        return BigDecimal.valueOf(cents).movePointLeft(2).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String text(String value) {
        return StringUtils.isEmpty(value) ? "-" : value;
    }
}
