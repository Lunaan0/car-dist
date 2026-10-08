package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.DistAfterSaleCase;
import com.ruoyi.server.entity.domain.DistEquityGrant;
import com.ruoyi.server.entity.domain.DistFinanceSettlement;
import com.ruoyi.server.entity.domain.DistSalesLead;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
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
    public static final String EVENT_ORDER_PAID_NOTIFICATION = "ORDER_PAID_NOTIFICATION";
    public static final String EVENT_ORDER_CREATED_NOTIFICATION = "ORDER_CREATED_NOTIFICATION";
    public static final String EVENT_ORDER_DEPOSIT_PAID_NOTIFICATION = "ORDER_DEPOSIT_PAID_NOTIFICATION";
    public static final String EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION = "ORDER_CONTRACT_SIGNED_NOTIFICATION";
    public static final String EVENT_ORDER_VEHICLE_ALLOCATED_NOTIFICATION = "ORDER_VEHICLE_ALLOCATED_NOTIFICATION";
    public static final String EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION = "ORDER_READY_FOR_DELIVERY_NOTIFICATION";
    public static final String EVENT_ORDER_CANCELLED_NOTIFICATION = "ORDER_CANCELLED_NOTIFICATION";
    public static final String EVENT_ORDER_DELIVERED_NOTIFICATION = "ORDER_DELIVERED_NOTIFICATION";
    public static final String EVENT_LOAN_MATERIALS_SUBMITTED = "LOAN_MATERIALS_SUBMITTED";
    public static final String EVENT_LOAN_FINANCE_APPROVED = "LOAN_FINANCE_APPROVED";
    public static final String EVENT_LOAN_FINANCE_REJECTED = "LOAN_FINANCE_REJECTED";
    public static final String EVENT_LOAN_FINANCE_FUNDED = "LOAN_FINANCE_FUNDED";
    public static final String EVENT_PURCHASE_FEES_CONFIRMED = "PURCHASE_FEES_CONFIRMED";
    public static final String EVENT_LEAD_NOTIFICATION = "LEAD_NOTIFICATION";
    public static final String EVENT_AFTER_SALE_NOTIFICATION = "AFTER_SALE_NOTIFICATION";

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
    /** 字段注入保持历史单测构造器兼容；正式运行时必须写入同一业务事务的 Outbox。 */
    @Autowired(required = false)
    private IBusinessOutboxService outboxService;
    @Autowired(required = false)
    private AgentNotificationService agentNotificationService;

    /**
     * Outbox consumer entry point for order notifications. It dispatches synchronously and propagates transient
     * delivery failures so the outbox lease can retry. Transaction-side callers keep using the deferred methods above.
     */
    public void dispatchOrderNotificationFromOutbox(String eventType, CarOrder order, DistUser customer, String reason,
                                                     String eventVersion) {
        if (order == null || order.getId() == null) {
            throw new ServiceException("订单通知缺少订单信息");
        }
        String outId;
        String status;
        String version = StringUtils.isEmpty(eventVersion) ? "v1" : eventVersion;
        if (EVENT_ORDER_CREATED_NOTIFICATION.equals(eventType)) {
            outId = "order-created:" + order.getId() + ":" + version;
            status = "订单已创建，待支付定金";
        } else if (EVENT_ORDER_DEPOSIT_PAID_NOTIFICATION.equals(eventType)) {
            outId = "order-deposit-paid:" + order.getId() + ":" + version;
            status = "定金已支付，待签署合同";
        } else if (EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION.equals(eventType)) {
            outId = "order-contract-signed:" + order.getId() + ":" + version;
            status = "购车合同已生效";
        } else if (EVENT_ORDER_VEHICLE_ALLOCATED_NOTIFICATION.equals(eventType)) {
            outId = "order-vehicle-allocated:" + order.getId() + ":" + version;
            status = "车辆已分配";
        } else if (EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION.equals(eventType)) {
            outId = "order-ready-delivery:" + order.getId() + ":" + version;
            status = "款项和车辆已就绪，待交付";
        } else if (EVENT_ORDER_PAID_NOTIFICATION.equals(eventType)) {
            outId = "order-paid:" + order.getId() + ":" + version;
            status = "已完成支付";
        } else if (EVENT_ORDER_CANCELLED_NOTIFICATION.equals(eventType)) {
            outId = "order-cancelled:" + order.getId() + ":" + version;
            status = StringUtils.isEmpty(reason) ? "已取消" : "已取消：" + reason;
        } else if (EVENT_ORDER_DELIVERED_NOTIFICATION.equals(eventType)) {
            outId = "order-delivered:" + order.getId() + ":" + version;
            status = "已完成交付";
        } else {
            throw new ServiceException("未知的订单通知事件: " + eventType);
        }
        Map<String, String> params = Map.of(
            "orderNo", text(order.getOrderNo()),
            "customerName", customerName(customer),
            "orderStatus", status,
            "storeId", order.getStoreId() == null ? "" : String.valueOf(order.getStoreId()),
            "businessNo", text(order.getOrderNo())
        );
        // The outbox consumer owns backend delivery as well as App recipients. This explicit call
        // is retryable; the legacy dispatch path remains idempotent if it already created the notice.
        messageNotifyService.publishBackendSceneNotificationFromOutbox(SCENE_ORDER, outId, params);
        dispatch(SCENE_ORDER, order.getReferrerUserId(), outId, params, true);
        dispatchStoreManagersFromOutbox(SCENE_ORDER, order.getStoreId(), outId, params);
        dispatchAgentForStore(SCENE_ORDER, order.getStoreId(), outId, params, "ORDER", order.getId());
    }

    /**
     * 将贷款和最终费用状态告知订单归属业务员，并只在需要门店介入或后续协同时通知店长。
     * 金融、财务后台待办由订单部门编排服务单独生成，本入口禁止再次桥接后台通知。
     */
    public void dispatchOrderFinanceStatusFromOutbox(String eventType, CarOrder order, DistUser customer,
                                                      String eventVersion, String reason) {
        if (order == null || order.getId() == null) {
            throw new ServiceException("订单金融通知缺少订单信息");
        }
        String token;
        String status;
        boolean notifyStore;
        if (EVENT_LOAN_MATERIALS_SUBMITTED.equals(eventType)) {
            token = "order-loan-materials-submitted";
            status = "贷款资料已提交，金融部门审核中";
            notifyStore = false;
        } else if (EVENT_LOAN_FINANCE_APPROVED.equals(eventType)) {
            token = "order-loan-approved";
            status = "金融方案审批已通过，等待银行放款";
            notifyStore = false;
        } else if (EVENT_LOAN_FINANCE_REJECTED.equals(eventType)) {
            token = "order-loan-rejected";
            status = StringUtils.isEmpty(reason) ? "金融方案审批未通过，请及时补充资料"
                : "金融方案审批未通过：" + reason;
            notifyStore = true;
        } else if (EVENT_LOAN_FINANCE_FUNDED.equals(eventType)) {
            token = "order-loan-funded";
            status = "银行贷款已放款，订单可继续办理";
            notifyStore = true;
        } else if (EVENT_PURCHASE_FEES_CONFIRMED.equals(eventType)) {
            token = "order-fees-confirmed";
            status = "最终落地费用已确认，待支付尾款";
            notifyStore = true;
        } else {
            return;
        }
        String outId = token + ":" + order.getId() + ":"
            + (StringUtils.isEmpty(eventVersion) ? "v1" : eventVersion);
        Map<String, String> params = Map.of(
            "orderNo", text(order.getOrderNo()),
            "customerName", customerName(customer),
            "orderStatus", status,
            "storeId", order.getStoreId() == null ? "" : String.valueOf(order.getStoreId()),
            "businessNo", text(order.getOrderNo())
        );
        dispatch(SCENE_ORDER, order.getReferrerUserId(), outId, params, true, false);
        if (notifyStore) {
            dispatchStoreManagersFromOutbox(SCENE_ORDER, order.getStoreId(), outId, params, false);
        }
        dispatchAgentForStore(SCENE_ORDER, order.getStoreId(), outId, params, "ORDER", order.getId());
    }

    /** Dispatches a durable lead event from the outbox and propagates delivery failures for retry. */
    public void dispatchLeadNotificationFromOutbox(DistSalesLead lead, String eventType, String statusLabel) {
        if (lead == null || lead.getId() == null) {
            throw new ServiceException("线索通知缺少线索信息");
        }
        String outId = eventType + ":" + lead.getId();
        Map<String, String> params = Map.of(
            "customerName", text(lead.getCustomerName()),
            "carModelName", text(lead.getDesiredCarModelName()),
            "leadStatus", text(statusLabel),
            "storeId", lead.getStoreId() == null ? "" : String.valueOf(lead.getStoreId()),
            "businessNo", "LEAD-" + lead.getId()
        );
        boolean unassignedLead = "lead-created".equals(eventType);
        boolean followUpOverdue = eventType.startsWith("lead-followup-overdue:");
        boolean highValueLost = eventType.equals("lead-status:invalid")
            && lead.getLeadLevel() == com.ruoyi.server.enums.SalesLeadLevel.A;
        if (unassignedLead || followUpOverdue || highValueLost) {
            messageNotifyService.publishBackendSceneNotificationFromOutbox(SCENE_LEAD, outId, params);
        }
        if (!unassignedLead && lead.getAssignedSalesmanId() != null) {
            dispatch(SCENE_LEAD, lead.getAssignedSalesmanId(), outId, params, true);
        }
        // 普通个人跟进不广播给整店；仅无人认领、跟进超时和高价值流失需要店长介入。
        if (unassignedLead || followUpOverdue || highValueLost) {
            dispatchStoreManagersFromOutbox(SCENE_LEAD, lead.getStoreId(), outId, params);
        }
        // 代理端只接收需要管理介入的线索提醒；负责人本人状态变化属于个人消息，避免把
        // “已分配给您”等文案广播给辖区代理。普通线索跟进仍由店长的专项提醒链路处理。
        if (unassignedLead || followUpOverdue || highValueLost) {
            dispatchAgentForStore(SCENE_LEAD, lead.getStoreId(), outId, params, "LEAD", lead.getId());
        }
    }

    /** Dispatches a durable after-sale event from the outbox and propagates delivery failures for retry. */
    public void dispatchAfterSaleNotificationFromOutbox(DistAfterSaleCase afterSaleCase, CarOrder order,
                                                         DistUser customer, String eventCode, String statusLabel) {
        if (afterSaleCase == null || afterSaleCase.getId() == null || StringUtils.isEmpty(eventCode)) {
            throw new ServiceException("售后通知缺少案件或事件信息");
        }
        String outId = "created".equals(eventCode)
            ? "after-sale-created:" + afterSaleCase.getId()
            : "after-sale-status:" + afterSaleCase.getId() + ":" + eventCode;
        Map<String, String> params = Map.of(
            "serviceNo", text(afterSaleCase.getCaseNo()), "customerName", customerName(customer),
            "caseTitle", text(afterSaleCase.getTitle()), "caseStatus", text(statusLabel),
            "storeId", order == null || order.getStoreId() == null ? "" : String.valueOf(order.getStoreId()),
            "businessNo", text(afterSaleCase.getCaseNo())
        );
        messageNotifyService.publishBackendSceneNotificationFromOutbox(SCENE_AFTER_SALE, outId, params);
        if (order == null) {
            return;
        }
        dispatch(SCENE_AFTER_SALE, order.getReferrerUserId(), outId, params, true);
        dispatchStoreManagersFromOutbox(SCENE_AFTER_SALE, order.getStoreId(), outId, params);
        dispatchAgentForStore(SCENE_AFTER_SALE, order.getStoreId(), outId, params,
            "AFTER_SALE_CASE", afterSaleCase.getId());
    }

    /**
     * 维保和救援订单复用售后场景模板，但使用独立业务键，避免与售后案件 ID 碰撞。
     * 调用方是 Outbox 消费器，因此任一收件端失败都必须向上抛出以触发重试。
     */
    public void dispatchServiceOrderNotificationFromOutbox(String serviceType, Long orderId, String serviceNo,
                                                            Long salesmanUserId, Long storeId, String customerName,
                                                            String eventCode, String statusLabel) {
        if (orderId == null || StringUtils.isEmpty(serviceType) || StringUtils.isEmpty(eventCode)) {
            throw new ServiceException("服务订单通知缺少订单类型、订单或事件信息");
        }
        String outId = ServiceOrderNotificationService.outId(serviceType, orderId, eventCode);
        String serviceName = ServiceOrderNotificationService.TYPE_RESCUE.equals(serviceType)
            ? "道路救援" : "上门维保";
        Map<String, String> params = Map.of(
            "serviceNo", text(serviceNo),
            "customerName", text(customerName),
            "caseTitle", serviceName,
            "caseStatus", text(statusLabel),
            "storeId", storeId == null ? "" : String.valueOf(storeId),
            "businessNo", text(serviceNo)
        );
        messageNotifyService.publishBackendSceneNotificationFromOutbox(SCENE_AFTER_SALE, outId, params);
        if (salesmanUserId != null) {
            dispatch(SCENE_AFTER_SALE, salesmanUserId, outId, params, true);
        }
        dispatchStoreManagersFromOutbox(SCENE_AFTER_SALE, storeId, outId, params);
        dispatchAgentForStore(SCENE_AFTER_SALE, storeId, outId, params, "MAINTENANCE_ORDER", orderId);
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
        Map<String, String> params = Map.of(
            "orderNo", text(order.getOrderNo()),
            "customerName", customerName(customer),
            "expireDate", policy.getExpiryDate().toString(),
            "daysUntilExpiry", String.valueOf(daysUntilExpiry)
        );
        // 续保由 Outbox 消费。这里不能沿用普通业务通知的“记录后吞异常”语义，
        // 否则配置读取、日志/站内通知落库等暂时性故障会让 Outbox 仍被标记为已发布，
        // 后续不再重试，形成一条永久丢失的续保提醒。
        dispatchStoreManager(SCENE_INSURANCE_RENEWAL, manager, outId, params, true);
        dispatchAgentForStore(SCENE_INSURANCE_RENEWAL, order.getStoreId(), outId, params, "ORDER", order.getId());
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
        String outId = "commission-settlement-" + eventType + ":" + settlement.getId() + ":"
            + settlement.getBeneficiaryUserId();
        Map<String, String> params = Map.of(
                "settlementNo", text(settlement.getSettlementNo()),
                "amount", amountYuan(settlement.getTotalAmountCents()),
                "settlementStatus", settlementStatus
        );
        if (propagateFailure) {
            messageNotifyService.publishBackendSceneNotificationFromOutbox(SCENE_COMMISSION, outId, params);
        }
        dispatchAfterCommit(SCENE_COMMISSION, settlement.getBeneficiaryUserId(), outId, params, propagateFailure);
        DistUser beneficiary = settlement.getBeneficiaryUserId() == null
            ? null : distUserService.getById(settlement.getBeneficiaryUserId());
        notifyStoreManagers(SCENE_COMMISSION, beneficiary == null ? null : beneficiary.getStoreId(), outId, Map.of(
                "settlementNo", text(settlement.getSettlementNo()),
                "amount", amountYuan(settlement.getTotalAmountCents()),
                "settlementStatus", settlementStatus
            ));
        dispatchAfterCommitAgentNotification(SCENE_COMMISSION, beneficiary == null ? null : beneficiary.getStoreId(),
            outId, params, "COMMISSION", null);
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
        dispatchAfterCommitAgentNotification(SCENE_BENEFIT, grant.getStoreId(), outId,
            Map.of("benefitName", "股权期权权益"), "BENEFIT", null);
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
        dispatchAfterCommitAgentNotification(SCENE_PERFORMANCE, salesman == null ? null : salesman.getStoreId(),
            "performance-daily:" + period + ":" + salesmanId,
            Map.of("period", period, "amount", amountYuan(amountCents)), "PERFORMANCE", null);
    }

    /**
     * Notification MQ 消费者专用入口。消费者已经处于提交后的可靠处理事务，不能再次注册
     * afterCommit 回调；渠道异常必须抛出给消费者的定向重试链路。
     */
    public void dispatchPerformanceFromOutbox(Long salesmanId, String period, Long amountCents) {
        if (salesmanId == null || StringUtils.isEmpty(period)) {
            throw new ServiceException("业务员业绩通知缺少接收人或统计周期");
        }
        dispatch(SCENE_PERFORMANCE, salesmanId, "performance-daily:" + period + ":" + salesmanId,
            Map.of("period", period, "amount", amountYuan(amountCents)), true);
        DistUser salesman = distUserService.getById(salesmanId);
        Long storeId = salesman == null ? null : salesman.getStoreId();
        String outId = "performance-daily:" + period + ":" + salesmanId;
        Map<String, String> params = Map.of("period", period, "amount", amountYuan(amountCents));
        dispatchStoreManagersFromOutbox(SCENE_PERFORMANCE, storeId, outId, params);
        dispatchAgentForStore(SCENE_PERFORMANCE, storeId, outId, params, "PERFORMANCE", null);
    }

    /** Notification 消费者调用的单接收人渠道派发入口。 */
    public void dispatchSceneFromOutbox(String sceneCode, Long receiverUserId, String outId,
                                         Map<String, String> templateParams) {
        dispatch(sceneCode, receiverUserId, outId, templateParams == null ? Map.of() : templateParams, true);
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
        dispatchAfterCommit(() -> {
            if (agentNotificationService != null) {
                agentNotificationService.dispatchToAllFromOutbox(SCENE_SYSTEM_ANNOUNCEMENT,
                    "system-notice:" + noticeId, Map.of("noticeTitle", noticeTitle), "SYSTEM_NOTICE", noticeId);
            }
        });
    }

    /**
     * 主业务通常处于事务中，通知必须等主事务提交成功后再执行，防止业务回滚后通知中心仍出现无效消息。
     * 非事务调用（定时任务、公告发布入口）直接执行，保持调用行为可预期。
     */
    private void dispatchAfterCommitAgentNotification(String sceneCode, Long storeId, String outId,
                                                       Map<String, String> templateParams,
                                                       String businessTargetType, Long businessOrderId) {
        dispatchAfterCommit(() -> dispatchAgentForStore(sceneCode, storeId, outId, templateParams,
            businessTargetType, businessOrderId));
    }

    private void dispatchAgentForStore(String sceneCode, Long storeId, String outId,
                                       Map<String, String> templateParams,
                                       String businessTargetType, Long businessOrderId) {
        if (agentNotificationService != null) {
            agentNotificationService.dispatchForStoreFromOutbox(sceneCode, storeId, outId,
                templateParams, businessTargetType, businessOrderId);
        }
    }

    private void dispatchAfterCommit(String sceneCode, Long receiverUserId, String outId,
                                      Map<String, String> templateParams) {
        dispatchAfterCommit(sceneCode, receiverUserId, outId, templateParams, false);
    }

    private void dispatchAfterCommit(String sceneCode, Long receiverUserId, String outId,
                                     Map<String, String> templateParams, boolean propagateFailure) {
        if (outboxService != null) {
            if (receiverUserId == null || StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outId)) {
                return;
            }
            Map<String, Object> payload = new java.util.LinkedHashMap<>();
            payload.put("sceneCode", sceneCode);
            payload.put("receiverUserId", receiverUserId);
            payload.put("outId", outId);
            payload.put("templateParams", templateParams == null ? Map.of() : Map.copyOf(templateParams));
            outboxService.append("salesman_notification", receiverUserId, "SALESMAN_SCENE_NOTIFICATION",
                "salesman-scene:" + sceneCode + ":" + receiverUserId + ":" + outId, payload);
            return;
        }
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
        dispatch(sceneCode, receiverUserId, outId, templateParams, propagateFailure, true);
    }

    private void dispatch(String sceneCode, Long receiverUserId, String outId, Map<String, String> templateParams,
                          boolean propagateFailure, boolean publishBackend) {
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
            if (publishBackend) {
                messageNotifyService.dispatchSceneNotification(dto);
            } else {
                messageNotifyService.dispatchRecipientSceneNotification(dto);
            }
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
    /**
     * The outbox consumer already runs after the producer transaction, so it must not register an afterCommit callback.
     * A failed recipient throws to retain the event for retry; previously delivered recipients are protected by the
     * dispatch-log idempotency key.
     */
    private void dispatchStoreManagersFromOutbox(String sceneCode, Long storeId, String outId,
                                                  Map<String, String> templateParams) {
        dispatchStoreManagersFromOutbox(sceneCode, storeId, outId, templateParams, true);
    }

    private void dispatchStoreManagersFromOutbox(String sceneCode, Long storeId, String outId,
                                                  Map<String, String> templateParams, boolean publishBackend) {
        if (storeId == null) {
            return;
        }
        List<DistUser> managers = distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getStoreId, storeId)
            .eq(DistUser::getRoleType, DistUserRoleType.STORE)
            .eq(DistUser::getStatus, false)
            .and(wrapper -> wrapper.isNull(DistUser::getJobStatus)
                .or().eq(DistUser::getJobStatus, "")
                .or().eq(DistUser::getJobStatus, "active")));
        for (DistUser manager : managers) {
            if (manager.getId() != null) {
                dispatchStoreManager(sceneCode, manager, outId, templateParams, true, publishBackend);
            }
        }
    }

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
        dispatchStoreManager(sceneCode, manager, outId, templateParams, propagateFailure, true);
    }

    private void dispatchStoreManager(String sceneCode, DistUser manager, String outId,
                                      Map<String, String> templateParams, boolean propagateFailure,
                                      boolean publishBackend) {
        if (manager.getStoreId() == null || !isActiveStoreManager(manager)) {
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
            if (publishBackend) {
                messageNotifyService.dispatchSceneNotification(dto);
            } else {
                messageNotifyService.dispatchRecipientSceneNotification(dto);
            }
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
