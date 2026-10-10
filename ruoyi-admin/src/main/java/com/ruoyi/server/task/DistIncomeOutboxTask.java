package com.ruoyi.server.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistAfterSaleCase;
import com.ruoyi.server.entity.domain.DistSalesLead;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.service.IDistFinanceCenterService;
import com.ruoyi.server.service.InsuranceRenewalNotificationService;
import com.ruoyi.server.service.IDistDepartmentTaskService;
import com.ruoyi.server.service.ReferralRewardOrchestrationService;
import com.ruoyi.server.service.RepaymentReminderService;
import com.ruoyi.server.service.AgentNotificationService;
import com.ruoyi.server.service.StoreReferralService;
import com.ruoyi.server.service.ReferralIncomeProjectionService;
import com.ruoyi.server.service.SalesmanBusinessNotificationService;
import com.ruoyi.server.service.ServiceOrderNotificationService;
import com.ruoyi.server.service.VehicleMaintenancePlanService;
import com.ruoyi.server.service.MaintenanceAppointmentChangeService;
import com.ruoyi.server.service.DistMessageNotifyService;
import com.ruoyi.server.service.ServiceTechnicianPerformanceService;
import com.ruoyi.server.service.StoreRevenueSnapshotService;
import com.ruoyi.server.mq.DistMqProperties;
import com.ruoyi.server.mq.BusinessEventRouting;
import com.ruoyi.server.mq.BusinessEventTypes;
import com.ruoyi.server.enums.PaymentBizType;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistSalesLeadMapper;
import com.ruoyi.server.service.IDistUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 近实时消费收益相关业务事件。
 *
 * <p>当前消费者复用幂等台账同步器；后续可按事件类型拆成更细的消费者而不改变生产端。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DistIncomeOutboxTask {

    /**
     * 已接入通用业务编排链路的事件。显式注册可以区分“当前消费者无需动作”和“系统根本不认识该事件”，
     * 防止拼写错误或遗漏消费者的事件被静默标记为已发布。
     */
    private static final Set<String> REGISTERED_BUSINESS_EVENT_TYPES = Set.of(
        "CAR_ORDER_CREATED",
        "CAR_ORDER_CANCELLED",
        "CONTRACT_SIGNED",
        "VEHICLE_ALLOCATED",
        "CAR_DEPOSIT_PAID",
        "CAR_FINAL_PAYMENT_PAID",
        "PURCHASE_FEES_CONFIRMED",
        "PURCHASE_FEE_STATUS_CHANGED",
        "LOAN_MATERIALS_SUBMITTED",
        "LOAN_FINANCE_APPROVED",
        "LOAN_FINANCE_REJECTED",
        "LOAN_FINANCE_FUNDED",
        "INSURANCE_POLICY_EFFECTIVE",
        "LICENSE_PROCESSING",
        "TEMP_PLATE_RELEASED_FOR_DELIVERY",
        "LICENSE_COMPLETED",
        "VEHICLE_DELIVERED",
        "PAYMENT_COMPLETED",
        "PAYMENT_REFUNDED",
        "STORE_ACCOUNT_ENABLED",
        StoreReferralService.EVENT_STORE_REFERRAL_RECONCILE_REQUESTED,
        BusinessEventRouting.MAINTENANCE_ORDER_COMPLETED,
        "CHARGING_ORDER_COMPLETED",
        BusinessEventRouting.RESCUE_ORDER_COMPLETED,
        BusinessEventRouting.ACCESSORY_ORDER_COMPLETED,
        "LOAN_REFERRAL_PAYMENT_WORK_CREATED",
        "LOAN_SETTLEMENT_WORK_CREATED",
        "LOAN_SETTLEMENT_PAID",
        BusinessEventTypes.DIRECT_COMMISSION_AUTO_SETTLE_REQUESTED,
        "INCOME_PROJECTION_REFRESH_REQUESTED"
    );

    private final IBusinessOutboxService outboxService;
    private final IDistFinanceCenterService financeCenterService;
    private final IDistDepartmentTaskService orderDepartmentTaskService;
    private final ReferralRewardOrchestrationService referralRewardOrchestrationService;
    private final ReferralIncomeProjectionService referralIncomeProjectionService;
    private final InsuranceRenewalNotificationService insuranceRenewalNotificationService;
    private final SalesmanBusinessNotificationService salesmanBusinessNotificationService;
    private final ServiceOrderNotificationService serviceOrderNotificationService;
    private final DistMessageNotifyService distMessageNotifyService;
    private final DistOrderMapper distOrderMapper;
    private final DistSalesLeadMapper distSalesLeadMapper;
    private final DistAfterSaleCaseMapper distAfterSaleCaseMapper;
    private final IDistUserService distUserService;
    private final ObjectMapper objectMapper;
    private final VehicleMaintenancePlanService vehicleMaintenancePlanService;
    private final MaintenanceAppointmentChangeService maintenanceAppointmentChangeService;
    private final RepaymentReminderService repaymentReminderService;
    /** 技师绩效是旁路投影；旧版离线任务构造时可不提供，正式应用由 Spring 注入。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ServiceTechnicianPerformanceService technicianPerformanceService;

    /** 代理收件箱是提现等个人通知的旁路能力，Bean 缺失时不影响原有 Outbox 消费。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AgentNotificationService agentNotificationService;

    /** 迁移灰度前由旧 Outbox 任务兼容维护门店实收快照；迁移后由财务 MQ 消费者接管。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private StoreRevenueSnapshotService storeRevenueSnapshotService;

    @Value("${dist.mq.legacy-outbox-consumer-enabled:true}")
    private boolean legacyOutboxConsumerEnabled;

    private final DistMqProperties mqProperties;

    @Scheduled(fixedDelayString = "${dist.finance.outbox.fixed-delay-ms:3000}")
    public void consumeIncomeEvents() {
        if (!legacyOutboxConsumerEnabled) {
            return;
        }
        // MQ 总开关关闭时必须由本地 Outbox 接管全部事件；即使部署环境残留了迁移名单，
        // 也不能让技师完成事件停留在无人消费的 RabbitMQ 分支。
        Set<String> migratedEventTypes = mqProperties.isEnabled()
            ? mqProperties.getMigratedEventTypes() : Set.of();
        List<BusinessOutbox> events = outboxService.listLegacyPending(100, migratedEventTypes);
        for (BusinessOutbox event : events) {
            // 多实例可能读取到同一批候选事件；只有取得租约的实例可以执行后续业务副作用。
            String claimToken = outboxService.tryClaimForLegacy(event.getId());
            if (claimToken == null) {
                continue;
            }
            try {
                if (SalesmanBusinessNotificationService.EVENT_ORDER_CREATED_NOTIFICATION.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_ORDER_DEPOSIT_PAID_NOTIFICATION.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_ORDER_VEHICLE_ALLOCATED_NOTIFICATION.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_ORDER_PAID_NOTIFICATION.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_ORDER_DELIVERED_NOTIFICATION.equals(event.getEventType())) {
                    dispatchOrderNotification(event);
                } else if (SalesmanBusinessNotificationService.EVENT_LEAD_NOTIFICATION.equals(event.getEventType())) {
                    dispatchLeadNotification(event);
                } else if (SalesmanBusinessNotificationService.EVENT_AFTER_SALE_NOTIFICATION.equals(event.getEventType())) {
                    dispatchAfterSaleNotification(event);
                } else if (ServiceOrderNotificationService.EVENT_TYPE.equals(event.getEventType())) {
                    serviceOrderNotificationService.dispatchFromOutbox(event);
                } else if (SalesmanBusinessNotificationService.EVENT_COMMISSION_SETTLEMENT_CONFIRMED.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_COMMISSION_SETTLEMENT_PAID.equals(event.getEventType())) {
                    dispatchCommissionSettlementNotification(event);
                } else if (InsuranceRenewalNotificationService.EVENT_TYPE_INSURANCE_RENEWAL_DUE.equals(event.getEventType())) {
                    insuranceRenewalNotificationService.dispatchDueNotification(event);
                } else if (DistMessageNotifyService.EVENT_BACKEND_SCENE_PUBLISH.equals(event.getEventType())) {
                    dispatchBackendScenePublish(event);
                } else if (DistMessageNotifyService.EVENT_BACKEND_SCENE_PROCESS.equals(event.getEventType())) {
                    dispatchBackendSceneProcess(event);
                } else if (DistMessageNotifyService.EVENT_PERSONAL_SCENE_PUBLISH.equals(event.getEventType())) {
                    dispatchPersonalScenePublish(event);
                } else if (VehicleMaintenancePlanService.EVENT_NOTIFICATION.equals(event.getEventType())) {
                    vehicleMaintenancePlanService.dispatchNotificationFromOutbox(event);
                } else if (MaintenanceAppointmentChangeService.EVENT_NOTIFICATION.equals(event.getEventType())) {
                    maintenanceAppointmentChangeService.dispatchNotificationFromOutbox(event);
                } else if (RepaymentReminderService.EVENT_NOTIFICATION.equals(event.getEventType())
                    || RepaymentReminderService.EVENT_DUE_NOTIFICATION.equals(event.getEventType())) {
                    repaymentReminderService.dispatchNotificationFromOutbox(event);
                } else if (BusinessEventTypes.PAYMENT_COMPLETED.equals(event.getEventType())
                    || BusinessEventTypes.PAYMENT_REFUNDED.equals(event.getEventType())) {
                    // 支付事件在旧 Outbox 模式下也必须进入财务责任域。
                    // 实收快照和佣金台账是两条独立副作用，只更新前者会造成门店“实收有金额、收益无记录”。
                    dispatchPaymentSnapshot(event);
                    financeCenterService.onBusinessEvent(event);
                } else if ("DELIVERY_SUBMITTED_FOR_OWNER_CONFIRMATION".equals(event.getEventType())
                    || "DELIVERY_REJECTED_BY_OWNER".equals(event.getEventType())) {
                    dispatchDeliveryConfirmationNotification(event);
                } else if (REGISTERED_BUSINESS_EVENT_TYPES.contains(event.getEventType())) {
                    String eventType = event.getEventType();
                    if (BusinessEventRouting.legacyOnlyEventTypes().contains(eventType)) {
                        // 贷款权益/结清工单的核心状态和后续人工处理均已在同步事务中完成；
                        // 此事件目前只保留审计轨迹。显式 no-op 防止它被误配置为 MQ 空消费者。
                        log.debug("已知 legacy-only Outbox 事件无需异步副作用，eventId={}, eventType={}",
                            event.getEventId(), eventType);
                    }
                    if (BusinessEventRouting.eventTypes(BusinessEventRouting.ORDER_WORKFLOW).contains(eventType)) {
                        orderDepartmentTaskService.onBusinessEvent(event);
                    }
                    if (BusinessEventRouting.eventTypes(BusinessEventRouting.NOTIFICATION).contains(eventType)) {
                        dispatchOrderFinanceStatus(event);
                    }
                    if (BusinessEventRouting.eventTypes(BusinessEventRouting.REFERRAL_REWARD).contains(eventType)) {
                        referralRewardOrchestrationService.onBusinessEvent(event);
                    }
                    if (BusinessEventRouting.eventTypes(BusinessEventRouting.FINANCE_LEDGER).contains(eventType)) {
                        financeCenterService.onBusinessEvent(event);
                    }
                    if (BusinessEventRouting.eventTypes(BusinessEventRouting.INCOME_PROJECTION).contains(eventType)) {
                        referralIncomeProjectionService.rebuildAffected(event);
                    }
                    if (BusinessEventRouting.eventTypes(BusinessEventRouting.AFTERSALE_MAINTENANCE).contains(eventType)) {
                        // 计划创建依赖已交付订单和实车绑定，放在交付事件消费阶段可兼容所有交付入口。
                        vehicleMaintenancePlanService.ensurePlanForDeliveredOrder(event.getAggregateId());
                        dispatchFormalDocumentsNotification(event);
                    }
                    if (BusinessEventRouting.technicianPerformanceEventTypes().contains(eventType)
                        && technicianPerformanceService != null) {
                        // MQ 未启用或该事件尚未迁移时，旧 Outbox 也必须维护技师累计服务量。
                        technicianPerformanceService.refreshFromCompletionOutbox(event);
                    }
                } else {
                    throw new IllegalArgumentException("未注册的 Outbox 事件类型: " + event.getEventType());
                }
                if (!outboxService.markLegacySucceeded(event.getId(), claimToken)) {
                    log.warn("收益事件已被其他实例处理或状态异常，eventId={}", event.getEventId());
                }
            } catch (Exception exception) {
                outboxService.markLegacyRetry(event.getId(), claimToken, exception.getMessage());
                log.error("收益事件消费失败，eventId={}", event.getEventId(), exception);
                // 同一聚合按 sequence 消费；前序失败后跳过本聚合后续事件，但继续处理其他聚合，
                // 避免一个高频失败聚合"饿死"其他聚合的事件处理。同一聚合的顺序由 listPending 的 notExists 子查询保证。
                continue;
            }
        }
    }

    private void dispatchPaymentSnapshot(BusinessOutbox event) throws Exception {
        if (storeRevenueSnapshotService == null) {
            return;
        }
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        PaymentBizType bizType = PaymentBizType.fromCode(payload.path("bizType").asText(null));
        Long bizId = payload.path("bizId").isMissingNode() ? event.getAggregateId() : payload.path("bizId").asLong();
        Long amount = payload.path("amountCents").asLong(0L);
        String timeText = payload.path("paidTime").asText(null);
        if (timeText == null || timeText.isBlank()) {
            timeText = payload.path("occurredAt").asText(null);
        }
        java.time.LocalDateTime occurredAt = timeText == null || timeText.isBlank()
            ? event.getCreateTime() : java.time.LocalDateTime.parse(timeText);
        if (BusinessEventTypes.PAYMENT_COMPLETED.equals(event.getEventType())) {
            storeRevenueSnapshotService.recordPayment(event.getEventId(), bizType, bizId, amount, occurredAt);
        } else {
            storeRevenueSnapshotService.rollbackPayment(event.getEventId(), bizType, bizId, amount, occurredAt);
        }
    }

    private void dispatchBackendScenePublish(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        String sceneCode = payload.path("sceneCode").asText(null);
        String outId = payload.path("outId").asText(null);
        if (sceneCode == null || outId == null) {
            throw new IllegalArgumentException("后台通知事件缺少场景或业务键");
        }
        if (payload.has("title") && payload.has("content") && payload.path("departmentNames").isArray()) {
            List<String> departments = new java.util.ArrayList<>();
            payload.path("departmentNames").forEach(item -> departments.add(item.asText()));
            // 仅作为 MQ 未迁移时的兼容消费；迁移后该事件只由 Notification 消费者处理。
            distMessageNotifyService.publishBackendSceneNotificationFromOutbox(sceneCode, outId, departments,
                payload.path("title").asText(), payload.path("content").asText(),
                payload.path("includeSuperAdmin").asBoolean(false));
            return;
        }
        Map<String, String> params = new LinkedHashMap<>();
        JsonNode paramsNode = payload.path("templateParams");
        if (paramsNode.isObject()) {
            paramsNode.fields().forEachRemaining(entry -> params.put(entry.getKey(), entry.getValue().asText("")));
        }
        distMessageNotifyService.publishBackendSceneNotificationFromOutbox(sceneCode, outId, params);
    }

    private void dispatchBackendSceneProcess(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        String sceneCode = payload.path("sceneCode").asText(null);
        String outId = payload.path("outId").asText(null);
        String outIdPrefix = payload.path("outIdPrefix").asText(null);
        String processStatus = payload.path("processStatus").asText(null);
        String remark = payload.path("remark").asText(null);
        if (sceneCode == null || (outId == null && outIdPrefix == null) || processStatus == null) {
            throw new IllegalArgumentException("后台待办事件缺少场景、业务键或状态");
        }
        if (outIdPrefix != null) {
            distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox(
                sceneCode, outIdPrefix, processStatus, remark);
        } else {
            distMessageNotifyService.processBackendSceneNotificationFromOutbox(sceneCode, outId, processStatus, remark);
        }
    }

    private void dispatchPersonalScenePublish(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        String sceneCode = payload.path("sceneCode").asText(null);
        long receiverUserId = payload.path("receiverUserId").asLong(0L);
        String outId = payload.path("outId").asText(null);
        String title = payload.path("title").asText(null);
        String content = payload.path("content").asText(null);
        String businessTargetType = payload.path("businessTargetType").asText(null);
        Long businessOrderId = payload.hasNonNull("businessOrderId") ? payload.path("businessOrderId").asLong() : null;
        if (sceneCode == null || receiverUserId <= 0L || outId == null) {
            throw new IllegalArgumentException("个人通知事件缺少关键字段");
        }
        if (payload.has("templateParams")) {
            JsonNode paramsNode = payload.path("templateParams");
            if (!paramsNode.isObject()) {
                throw new IllegalArgumentException("个人模板通知事件的模板参数格式错误");
            }
            Map<String, String> templateParams = new LinkedHashMap<>();
            paramsNode.fields().forEachRemaining(entry -> templateParams.put(entry.getKey(), entry.getValue().asText("")));
            distMessageNotifyService.publishPersonalInAppNotificationTemplateFromOutbox(
                sceneCode, receiverUserId, outId, templateParams, businessTargetType, businessOrderId);
            return;
        }
        distMessageNotifyService.publishPersonalInAppNotificationFromOutbox(
            sceneCode, receiverUserId, outId, title, content, businessTargetType, businessOrderId);
        // 本人在线提现通知包含受本人权限保护的申请入口，不复制到门店辖区其他代理收件箱。
        if (agentNotificationService != null && "withdrawal".equals(sceneCode) && !"ONLINE_WITHDRAWAL".equals(businessTargetType)) {
            DistUser receiver = distUserService.getById(receiverUserId);
            agentNotificationService.dispatchRenderedForStoreFromOutbox(sceneCode,
                receiver == null ? null : receiver.getStoreId(), outId, title, content,
                "WITHDRAWAL", businessOrderId);
        }
    }

    private void dispatchCommissionSettlementNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long settlementId = payload.path("settlementId").asLong(0L);
        long beneficiaryUserId = payload.path("beneficiaryUserId").asLong(0L);
        if (settlementId <= 0L || beneficiaryUserId <= 0L) {
            throw new IllegalArgumentException("佣金结算通知缺少结算单或接收人");
        }
        salesmanBusinessNotificationService.notifyCommissionSettlementEvent(
            event.getEventType(),
            settlementId,
            beneficiaryUserId,
            payload.path("settlementNo").asText("-"),
            payload.path("amountCents").asLong(0L)
        );
    }

    private void dispatchOrderNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long orderId = payload.path("orderId").asLong(0L);
        if (orderId <= 0L) {
            throw new IllegalArgumentException("订单通知缺少订单 ID");
        }
        com.ruoyi.server.entity.domain.CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) {
            throw new IllegalArgumentException("订单通知对应订单不存在: " + orderId);
        }
        String reason = payload.path("reason").asText(null);
        String eventVersion = payload.path("eventVersion").asText(null);
        salesmanBusinessNotificationService.dispatchOrderNotificationFromOutbox(event.getEventType(), order,
            order.getCustomerUserId() == null ? null : distUserService.getById(order.getCustomerUserId()), reason,
            eventVersion);
        completePreviousOrderStageTasks(event.getEventType(), orderId);
        if (SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION.equals(event.getEventType())) {
            // The exact key preserves cleanup for notifications created before event-versioning was introduced.
            distMessageNotifyService.processBackendSceneNotificationFromOutbox("order", "order-paid:" + orderId,
                "closed", "订单已取消");
            distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox("order", "order-paid:" + orderId + ":",
                "closed", "订单已取消");
            distMessageNotifyService.processBackendSceneNotificationFromOutbox("order", "order-cancelled:" + orderId,
                "closed", "订单已取消");
            distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox("order", "order-cancelled:" + orderId + ":",
                "closed", "订单已取消");
            closeOrderStageTasks(orderId, "closed", "订单已取消");
        } else if (SalesmanBusinessNotificationService.EVENT_ORDER_DELIVERED_NOTIFICATION.equals(event.getEventType())) {
            distMessageNotifyService.processBackendSceneNotificationFromOutbox("order", "order-paid:" + orderId,
                "completed", "订单已完成交付");
            distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox("order", "order-paid:" + orderId + ":",
                "completed", "订单已完成交付");
            distMessageNotifyService.processBackendSceneNotificationFromOutbox("order", "order-delivered:" + orderId,
                "completed", "订单已完成交付");
            distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox("order", "order-delivered:" + orderId + ":",
                "completed", "订单已完成交付");
            closeOrderStageTasks(orderId, "completed", "订单已完成交付");
        }
    }

    /**
     * 门店提交后的提醒只能发送给购车客户；客户退回后只提醒当前订单经办业务员和本门店店长。
     * 两类事件均不触碰订单、实车或佣金状态，避免消息失败干扰交付事实本身。
     */
    private void dispatchDeliveryConfirmationNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long orderId = payload.path("orderId").asLong(event.getAggregateId() == null ? 0L : event.getAggregateId());
        int revisionNo = payload.path("revisionNo").asInt(0);
        if (orderId <= 0L) {
            throw new IllegalArgumentException("交车确认通知缺少订单 ID");
        }
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) {
            throw new IllegalArgumentException("交车确认通知对应订单不存在: " + orderId);
        }
        String version = revisionNo > 0 ? String.valueOf(revisionNo) : "v1";
        if ("DELIVERY_SUBMITTED_FOR_OWNER_CONFIRMATION".equals(event.getEventType())) {
            if (order.getCustomerUserId() != null) {
                distMessageNotifyService.publishPersonalInAppNotificationTemplateFromOutbox("order", order.getCustomerUserId(),
                    "delivery-owner-confirm:" + orderId + ":" + version,
                    orderTemplateParams(order, "待确认车辆交付", "门店已提交交车资料，请进入购车订单确认是否已顺利提车。"), null, null);
            }
            return;
        }
        Map<String, String> templateParams = orderTemplateParams(order, "客户退回交车资料",
            "客户已退回第" + version + "轮交车资料，请查看原因并完成整改后重新提交。");
        if (order.getReferrerUserId() != null) {
            distMessageNotifyService.publishPersonalInAppNotificationTemplateFromOutbox("order", order.getReferrerUserId(),
                "delivery-owner-rejected:salesman:" + orderId + ":" + version, templateParams, null, null);
        }
        if (order.getStoreId() != null) {
            for (DistUser manager : distUserService.list(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getStoreId, order.getStoreId())
                .eq(DistUser::getRoleType, DistUserRoleType.STORE)
                .eq(DistUser::getStatus, false))) {
                if (manager.getId() != null) {
                    distMessageNotifyService.publishPersonalInAppNotificationTemplateFromOutbox("order", manager.getId(),
                        "delivery-owner-rejected:store:" + orderId + ":" + version, templateParams, null, null);
                }
            }
        }
    }

    /**
     * 客户确认交车后，统一通过已存在的交付事件提醒其自行办理正式车牌并上传双证。
     * 通知业务键按订单固定，Outbox 重放不会产生重复消息。
     */
    private void dispatchFormalDocumentsNotification(BusinessOutbox event) {
        Long orderId = event.getAggregateId();
        if (orderId == null || orderId <= 0L) {
            throw new IllegalArgumentException("正式双证提醒缺少订单 ID");
        }
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) {
            throw new IllegalArgumentException("正式双证提醒对应订单不存在: " + orderId);
        }
        if (order.getCustomerUserId() != null) {
            distMessageNotifyService.publishPersonalInAppNotificationTemplateFromOutbox("order", order.getCustomerUserId(),
                "formal-documents-requested:" + orderId,
                orderTemplateParams(order, "请上传车辆正式双证", "请自行办理正式车牌，并在购车订单中上传行驶证和机动车登记证书（绿本）。"), null, null);
        }
    }

    /** 旧消费任务与 MQ 消费者使用同一订单变量契约，保证降级链路也尊重当前场景模板。 */
    private Map<String, String> orderTemplateParams(CarOrder order, String status, String remark) {
        return Map.of(
            "orderNo", order.getOrderNo() == null || order.getOrderNo().isBlank() ? String.valueOf(order.getId()) : order.getOrderNo(),
            "customerName", "购车客户",
            "orderStatus", status,
            "orderRemark", remark);
    }

    private void dispatchOrderFinanceStatus(BusinessOutbox event) throws Exception {
        if (!Set.of(SalesmanBusinessNotificationService.EVENT_LOAN_MATERIALS_SUBMITTED,
            SalesmanBusinessNotificationService.EVENT_LOAN_FINANCE_APPROVED,
            SalesmanBusinessNotificationService.EVENT_LOAN_FINANCE_REJECTED,
            SalesmanBusinessNotificationService.EVENT_LOAN_FINANCE_FUNDED,
            SalesmanBusinessNotificationService.EVENT_PURCHASE_FEES_CONFIRMED).contains(event.getEventType())) {
            return;
        }
        CarOrder order = distOrderMapper.selectById(event.getAggregateId());
        if (order == null) {
            throw new IllegalArgumentException("订单金融通知对应订单不存在: " + event.getAggregateId());
        }
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        DistUser customer = order.getCustomerUserId() == null ? null : distUserService.getById(order.getCustomerUserId());
        salesmanBusinessNotificationService.dispatchOrderFinanceStatusFromOutbox(
            event.getEventType(), order, customer, event.getEventId(), payload.path("reason").asText(null));
    }

    private void closeOrderStageTasks(long orderId, String processStatus, String remark) {
        for (String prefix : List.of("order-created:", "order-deposit-paid:", "order-contract-signed:",
            "order-vehicle-allocated:", "order-ready-delivery:")) {
            distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox(
                "order", prefix + orderId + ":", processStatus, remark);
        }
    }

    /**
     * 订单进入下一阶段后，上一阶段的后台提醒已经失去处理意义，必须立即完成，不能一直累积到最终交付。
     * 每次同时关闭所有确定已经越过的前序阶段，用于兼容历史事件补发或中间通知曾发送失败的情况。
     */
    private void completePreviousOrderStageTasks(String eventType, long orderId) {
        List<String> completedPrefixes;
        if (SalesmanBusinessNotificationService.EVENT_ORDER_DEPOSIT_PAID_NOTIFICATION.equals(eventType)) {
            completedPrefixes = List.of("order-created:");
        } else if (SalesmanBusinessNotificationService.EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION.equals(eventType)) {
            completedPrefixes = List.of("order-created:", "order-deposit-paid:");
        } else if (SalesmanBusinessNotificationService.EVENT_ORDER_VEHICLE_ALLOCATED_NOTIFICATION.equals(eventType)) {
            completedPrefixes = List.of("order-created:", "order-deposit-paid:", "order-contract-signed:");
        } else if (SalesmanBusinessNotificationService.EVENT_ORDER_PAID_NOTIFICATION.equals(eventType)) {
            completedPrefixes = List.of("order-created:", "order-deposit-paid:");
        } else if (SalesmanBusinessNotificationService.EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION.equals(eventType)) {
            completedPrefixes = List.of("order-created:", "order-deposit-paid:", "order-contract-signed:",
                "order-vehicle-allocated:", "order-paid:");
        } else {
            return;
        }
        for (String prefix : completedPrefixes) {
            distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox(
                "order", prefix + orderId + ":", "completed", "订单已进入下一业务阶段");
        }
    }

    private void dispatchLeadNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long leadId = payload.path("leadId").asLong(0L);
        String eventKey = payload.path("eventKey").asText(null);
        String statusLabel = payload.path("statusLabel").asText(null);
        if (leadId <= 0L || eventKey == null || statusLabel == null) {
            throw new IllegalArgumentException("线索通知缺少线索、事件或状态信息");
        }
        DistSalesLead lead = distSalesLeadMapper.selectById(leadId);
        if (lead == null) {
            throw new IllegalArgumentException("线索通知对应线索不存在: " + leadId);
        }
        salesmanBusinessNotificationService.dispatchLeadNotificationFromOutbox(lead, eventKey, statusLabel);
    }

    private void dispatchAfterSaleNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long caseId = payload.path("afterSaleCaseId").asLong(0L);
        String eventCode = payload.path("eventCode").asText(null);
        String statusLabel = payload.path("statusLabel").asText(null);
        if (caseId <= 0L || eventCode == null || statusLabel == null) {
            throw new IllegalArgumentException("售后通知缺少案件、事件或状态信息");
        }
        DistAfterSaleCase afterSaleCase = distAfterSaleCaseMapper.selectById(caseId);
        if (afterSaleCase == null) {
            throw new IllegalArgumentException("售后通知对应案件不存在: " + caseId);
        }
        CarOrder order = afterSaleCase.getCarOrderId() == null ? null
            : distOrderMapper.selectById(afterSaleCase.getCarOrderId());
        Long customerUserId = order == null ? afterSaleCase.getUserId() : order.getCustomerUserId();
        DistUser customer = customerUserId == null ? null : distUserService.getById(customerUserId);
        salesmanBusinessNotificationService.dispatchAfterSaleNotificationFromOutbox(afterSaleCase, order, customer,
            eventCode, statusLabel);
        if (payload.path("autoComplete").asBoolean(false)) {
            String outId = "created".equals(eventCode)
                ? "after-sale-created:" + caseId : "after-sale-status:" + caseId + ":" + eventCode;
            distMessageNotifyService.processBackendSceneNotificationFromOutbox("after_sale", outId,
                "completed", "售后后台处理已完成");
        }
    }
}
