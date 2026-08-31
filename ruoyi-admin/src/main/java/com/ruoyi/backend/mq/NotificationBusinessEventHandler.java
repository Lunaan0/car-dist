package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistSalesLead;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistSalesLeadMapper;
import com.ruoyi.backend.service.DistMessageNotifyService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.InsuranceRenewalNotificationService;
import com.ruoyi.backend.service.MaintenanceAppointmentChangeService;
import com.ruoyi.backend.service.RepaymentReminderService;
import com.ruoyi.backend.service.SalesmanBusinessNotificationService;
import com.ruoyi.backend.service.ServiceOrderNotificationService;
import com.ruoyi.backend.service.VehicleMaintenancePlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 统一通知消费者。
 *
 * <p>保留 DistMessageNotifyService 原有的场景、接收人设置和通知日志幂等约束，业务服务不再自行处理渠道发送。
 * 站内通知已成功但外部渠道失败时由既有通知日志区分渠道结果，重试不会重复创建成功的站内通知。</p>
 */
@Component
@RequiredArgsConstructor
public class NotificationBusinessEventHandler implements BusinessEventHandler {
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

    @Override
    public String consumerName() { return BusinessEventRouting.NOTIFICATION; }

    @Override
    public Set<String> supportedEventTypes() { return BusinessEventRouting.eventTypes(consumerName()); }

    @Override
    public void handle(BusinessEventEnvelope envelope) throws Exception {
        BusinessOutbox event = envelope.toOutboxSnapshot(objectMapper);
        String type = event.getEventType();
        if (isOrderNotification(type)) {
            dispatchOrderNotification(event);
        } else if (SalesmanBusinessNotificationService.EVENT_LEAD_NOTIFICATION.equals(type)) {
            dispatchLeadNotification(event);
        } else if (SalesmanBusinessNotificationService.EVENT_AFTER_SALE_NOTIFICATION.equals(type)) {
            dispatchAfterSaleNotification(event);
        } else if (ServiceOrderNotificationService.EVENT_TYPE.equals(type)) {
            serviceOrderNotificationService.dispatchFromOutbox(event);
        } else if (SalesmanBusinessNotificationService.EVENT_COMMISSION_SETTLEMENT_CONFIRMED.equals(type)
            || SalesmanBusinessNotificationService.EVENT_COMMISSION_SETTLEMENT_PAID.equals(type)) {
            dispatchCommissionSettlementNotification(event);
        } else if (InsuranceRenewalNotificationService.EVENT_TYPE_INSURANCE_RENEWAL_DUE.equals(type)) {
            insuranceRenewalNotificationService.dispatchDueNotification(event);
        } else if ("SALESMAN_PERFORMANCE_NOTIFICATION".equals(type)) {
            dispatchSalesmanPerformanceNotification(event);
        } else if ("SALESMAN_SCENE_NOTIFICATION".equals(type)) {
            dispatchSalesmanSceneNotification(event);
        } else if (DistMessageNotifyService.EVENT_BACKEND_SCENE_PUBLISH.equals(type)) {
            dispatchBackendScenePublish(event);
        } else if (DistMessageNotifyService.EVENT_BACKEND_SCENE_PROCESS.equals(type)) {
            dispatchBackendSceneProcess(event);
        } else if (DistMessageNotifyService.EVENT_PERSONAL_SCENE_PUBLISH.equals(type)) {
            dispatchPersonalScenePublish(event);
        } else if (VehicleMaintenancePlanService.EVENT_NOTIFICATION.equals(type)) {
            vehicleMaintenancePlanService.dispatchNotificationFromOutbox(event);
        } else if (MaintenanceAppointmentChangeService.EVENT_NOTIFICATION.equals(type)) {
            maintenanceAppointmentChangeService.dispatchNotificationFromOutbox(event);
        } else if (RepaymentReminderService.EVENT_NOTIFICATION.equals(type)
            || RepaymentReminderService.EVENT_DUE_NOTIFICATION.equals(type)) {
            repaymentReminderService.dispatchNotificationFromOutbox(event);
        } else if (isOrderFinanceStatus(type)) {
            // 贷款审批、放款与费用确认没有单独的“通知包装事件”；它们本身是已落库的业务事实，
            // 由通知责任域独立生成收件人通知，不能因财务/订单消费者的状态影响发送。
            dispatchOrderFinanceStatus(event);
        } else if ("VEHICLE_DELIVERED".equals(type)) {
            // 正式双证提醒是交付后的派生服务，失败只影响提醒本身，不会回滚车辆已交付事实。
            dispatchFormalDocumentsNotification(event);
        } else if ("DELIVERY_SUBMITTED_FOR_OWNER_CONFIRMATION".equals(type)
            || "DELIVERY_REJECTED_BY_OWNER".equals(type)) {
            dispatchDeliveryConfirmationNotification(event);
        } else {
            throw new IllegalArgumentException("未注册的通知事件类型: " + type);
        }
    }

    private boolean isOrderNotification(String type) {
        return SalesmanBusinessNotificationService.EVENT_ORDER_CREATED_NOTIFICATION.equals(type)
            || SalesmanBusinessNotificationService.EVENT_ORDER_DEPOSIT_PAID_NOTIFICATION.equals(type)
            || SalesmanBusinessNotificationService.EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION.equals(type)
            || SalesmanBusinessNotificationService.EVENT_ORDER_VEHICLE_ALLOCATED_NOTIFICATION.equals(type)
            || SalesmanBusinessNotificationService.EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION.equals(type)
            || SalesmanBusinessNotificationService.EVENT_ORDER_PAID_NOTIFICATION.equals(type)
            || SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION.equals(type)
            || SalesmanBusinessNotificationService.EVENT_ORDER_DELIVERED_NOTIFICATION.equals(type);
    }

    private JsonNode payload(BusinessOutbox event) throws Exception { return objectMapper.readTree(event.getPayloadJson()); }

    private void dispatchBackendScenePublish(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event); String sceneCode = payload.path("sceneCode").asText(null); String outId = payload.path("outId").asText(null);
        if (sceneCode == null || outId == null) throw new IllegalArgumentException("后台通知事件缺少场景或业务键");
        if (payload.has("title") && payload.has("content") && payload.path("departmentNames").isArray()) {
            List<String> departments = new java.util.ArrayList<>();
            payload.path("departmentNames").forEach(item -> departments.add(item.asText()));
            distMessageNotifyService.publishBackendSceneNotificationFromOutbox(sceneCode, outId, departments,
                payload.path("title").asText(), payload.path("content").asText(),
                payload.path("includeSuperAdmin").asBoolean(false));
            return;
        }
        Map<String, String> params = new LinkedHashMap<>(); JsonNode paramsNode = payload.path("templateParams");
        if (paramsNode.isObject()) paramsNode.fields().forEachRemaining(entry -> params.put(entry.getKey(), entry.getValue().asText("")));
        distMessageNotifyService.publishBackendSceneNotificationFromOutbox(sceneCode, outId, params);
    }

    private void dispatchBackendSceneProcess(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event); String sceneCode = payload.path("sceneCode").asText(null); String outId = payload.path("outId").asText(null);
        String outIdPrefix = payload.path("outIdPrefix").asText(null); String processStatus = payload.path("processStatus").asText(null); String remark = payload.path("remark").asText(null);
        if (sceneCode == null || (outId == null && outIdPrefix == null) || processStatus == null) throw new IllegalArgumentException("后台待办事件缺少场景、业务键或状态");
        if (outIdPrefix != null) distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox(sceneCode, outIdPrefix, processStatus, remark);
        else distMessageNotifyService.processBackendSceneNotificationFromOutbox(sceneCode, outId, processStatus, remark);
    }

    private void dispatchPersonalScenePublish(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event); String sceneCode = payload.path("sceneCode").asText(null); long receiverUserId = payload.path("receiverUserId").asLong(0L);
        String outId = payload.path("outId").asText(null); String title = payload.path("title").asText(null); String content = payload.path("content").asText(null);
        String businessTargetType = payload.path("businessTargetType").asText(null);
        Long businessOrderId = payload.hasNonNull("businessOrderId") ? payload.path("businessOrderId").asLong() : null;
        if (sceneCode == null || receiverUserId <= 0L || outId == null) throw new IllegalArgumentException("个人通知事件缺少关键字段");
        if (payload.has("templateParams")) {
            JsonNode paramsNode = payload.path("templateParams");
            if (!paramsNode.isObject()) {
                throw new IllegalArgumentException("个人模板通知事件的模板参数格式错误");
            }
            Map<String, String> templateParams = new LinkedHashMap<>();
            paramsNode.fields().forEachRemaining(entry -> templateParams.put(entry.getKey(), entry.getValue().asText("")));
            distMessageNotifyService.publishPersonalInAppNotificationTemplateFromOutbox(sceneCode, receiverUserId,
                outId, templateParams, businessTargetType, businessOrderId);
            return;
        }
        // 未携带 templateParams 的历史事件保留其冻结正文，避免升级后改写已入队通知。
        distMessageNotifyService.publishPersonalInAppNotificationFromOutbox(sceneCode, receiverUserId, outId, title, content,
            businessTargetType, businessOrderId);
    }

    private void dispatchCommissionSettlementNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event); long settlementId = payload.path("settlementId").asLong(0L); long beneficiaryUserId = payload.path("beneficiaryUserId").asLong(0L);
        if (settlementId <= 0L || beneficiaryUserId <= 0L) throw new IllegalArgumentException("佣金结算通知缺少结算单或接收人");
        salesmanBusinessNotificationService.notifyCommissionSettlementEvent(event.getEventType(), settlementId, beneficiaryUserId,
            payload.path("settlementNo").asText("-"), payload.path("amountCents").asLong(0L));
    }

    /** 每日业绩事件由定时扫描器写入 Outbox；此处在消费者事务中执行渠道派发并保留失败重试。 */
    private void dispatchSalesmanPerformanceNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event);
        long salesmanId = payload.path("salesmanId").asLong(0L);
        String period = payload.path("period").asText(null);
        long amountCents = payload.path("amountCents").asLong(0L);
        if (salesmanId <= 0L || period == null || period.isBlank()) {
            throw new IllegalArgumentException("业务员业绩通知缺少接收人或统计周期");
        }
        salesmanBusinessNotificationService.dispatchPerformanceFromOutbox(salesmanId, period, amountCents);
    }

    /** 业务员单接收人通知的可靠入口，保留原有场景模板、渠道开关和通知日志幂等。 */
    private void dispatchSalesmanSceneNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event);
        String sceneCode = payload.path("sceneCode").asText(null);
        long receiverUserId = payload.path("receiverUserId").asLong(0L);
        String outId = payload.path("outId").asText(null);
        if (sceneCode == null || sceneCode.isBlank() || receiverUserId <= 0L || outId == null || outId.isBlank()) {
            throw new IllegalArgumentException("业务员场景通知缺少场景、接收人或业务键");
        }
        Map<String, String> params = new LinkedHashMap<>();
        JsonNode paramsNode = payload.path("templateParams");
        if (paramsNode.isObject()) {
            paramsNode.fields().forEachRemaining(entry -> params.put(entry.getKey(), entry.getValue().asText("")));
        }
        salesmanBusinessNotificationService.dispatchSceneFromOutbox(sceneCode, receiverUserId, outId, params);
    }

    private void dispatchOrderNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event); long orderId = payload.path("orderId").asLong(0L);
        if (orderId <= 0L) throw new IllegalArgumentException("订单通知缺少订单 ID");
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) throw new IllegalArgumentException("订单通知对应订单不存在: " + orderId);
        salesmanBusinessNotificationService.dispatchOrderNotificationFromOutbox(event.getEventType(), order,
            order.getCustomerUserId() == null ? null : distUserService.getById(order.getCustomerUserId()), payload.path("reason").asText(null), payload.path("eventVersion").asText(null));
        completePreviousOrderStageTasks(event.getEventType(), orderId);
        if (SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION.equals(event.getEventType())) {
            distMessageNotifyService.processBackendSceneNotificationFromOutbox("order", "order-paid:" + orderId, "closed", "订单已取消");
            distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox("order", "order-paid:" + orderId + ":", "closed", "订单已取消");
        }
    }

    /**
     * 门店提交后的提醒只涉及消息事实。客户确认前不会修改订单、实车或收益状态，消息失败可以安全重试。
     */
    private void dispatchDeliveryConfirmationNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event);
        long orderId = payload.path("orderId").asLong(event.getAggregateId() == null ? 0L : event.getAggregateId());
        int revisionNo = payload.path("revisionNo").asInt(0);
        if (orderId <= 0L) throw new IllegalArgumentException("交车确认通知缺少订单 ID");
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) throw new IllegalArgumentException("交车确认通知对应订单不存在: " + orderId);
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

    /** 交付成功后的双证提醒是派生服务，不影响订单已交付事实。 */
    private void dispatchFormalDocumentsNotification(BusinessOutbox event) {
        Long orderId = event.getAggregateId();
        if (orderId == null || orderId <= 0L) throw new IllegalArgumentException("正式双证提醒缺少订单 ID");
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) throw new IllegalArgumentException("正式双证提醒对应订单不存在: " + orderId);
        if (order.getCustomerUserId() != null) {
            distMessageNotifyService.publishPersonalInAppNotificationTemplateFromOutbox("order", order.getCustomerUserId(),
                "formal-documents-requested:" + orderId,
                orderTemplateParams(order, "请上传车辆正式双证", "请自行办理正式车牌，并在购车订单中上传行驶证和机动车登记证书（绿本）。"), null, null);
        }
    }

    /** 订单派生事件共用订单场景，通过状态和补充说明区分业务事实，不再为每个状态另建固定文案场景。 */
    private Map<String, String> orderTemplateParams(CarOrder order, String status, String remark) {
        return Map.of(
            "orderNo", order.getOrderNo() == null || order.getOrderNo().isBlank() ? String.valueOf(order.getId()) : order.getOrderNo(),
            "customerName", "购车客户",
            "orderStatus", status,
            "orderRemark", remark);
    }

    private boolean isOrderFinanceStatus(String eventType) {
        return Set.of(SalesmanBusinessNotificationService.EVENT_LOAN_MATERIALS_SUBMITTED,
            SalesmanBusinessNotificationService.EVENT_LOAN_FINANCE_APPROVED,
            SalesmanBusinessNotificationService.EVENT_LOAN_FINANCE_REJECTED,
            SalesmanBusinessNotificationService.EVENT_LOAN_FINANCE_FUNDED,
            SalesmanBusinessNotificationService.EVENT_PURCHASE_FEES_CONFIRMED).contains(eventType);
    }

    private void dispatchOrderFinanceStatus(BusinessOutbox event) {
        if (event.getAggregateId() == null) throw new IllegalArgumentException("订单金融通知缺少订单 ID");
        CarOrder order = distOrderMapper.selectById(event.getAggregateId());
        if (order == null) throw new IllegalArgumentException("订单金融通知对应订单不存在: " + event.getAggregateId());
        DistUser customer = order.getCustomerUserId() == null ? null : distUserService.getById(order.getCustomerUserId());
        JsonNode payload;
        try { payload = payload(event); } catch (Exception exception) { throw new IllegalArgumentException("订单金融通知正文非法", exception); }
        salesmanBusinessNotificationService.dispatchOrderFinanceStatusFromOutbox(event.getEventType(), order, customer,
            payload.path("eventVersion").asText(null), payload.path("reason").asText(null));
    }
    private void completePreviousOrderStageTasks(String eventType, long orderId) {
        List<String> prefixes;
        if (SalesmanBusinessNotificationService.EVENT_ORDER_DEPOSIT_PAID_NOTIFICATION.equals(eventType)) prefixes = List.of("order-created:");
        else if (SalesmanBusinessNotificationService.EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION.equals(eventType)) prefixes = List.of("order-created:", "order-deposit-paid:");
        else if (SalesmanBusinessNotificationService.EVENT_ORDER_VEHICLE_ALLOCATED_NOTIFICATION.equals(eventType)) prefixes = List.of("order-created:", "order-deposit-paid:", "order-contract-signed:");
        else if (SalesmanBusinessNotificationService.EVENT_ORDER_PAID_NOTIFICATION.equals(eventType)) prefixes = List.of("order-created:", "order-deposit-paid:");
        else if (SalesmanBusinessNotificationService.EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION.equals(eventType)) prefixes = List.of("order-created:", "order-deposit-paid:", "order-contract-signed:", "order-vehicle-allocated:", "order-paid:");
        else return;
        for (String prefix : prefixes) distMessageNotifyService.processBackendSceneNotificationsByOutIdPrefixFromOutbox("order", prefix + orderId + ":", "completed", "订单已进入下一业务阶段");
    }

    private void dispatchLeadNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event); long leadId = payload.path("leadId").asLong(0L); String eventKey = payload.path("eventKey").asText(null); String statusLabel = payload.path("statusLabel").asText(null);
        if (leadId <= 0L || eventKey == null || statusLabel == null) throw new IllegalArgumentException("线索通知缺少线索、事件或状态信息");
        DistSalesLead lead = distSalesLeadMapper.selectById(leadId);
        if (lead == null) throw new IllegalArgumentException("线索通知对应线索不存在: " + leadId);
        salesmanBusinessNotificationService.dispatchLeadNotificationFromOutbox(lead, eventKey, statusLabel);
    }

    private void dispatchAfterSaleNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = payload(event); long caseId = payload.path("afterSaleCaseId").asLong(0L); String eventCode = payload.path("eventCode").asText(null); String statusLabel = payload.path("statusLabel").asText(null);
        if (caseId <= 0L || eventCode == null || statusLabel == null) throw new IllegalArgumentException("售后通知缺少案件、事件或状态信息");
        DistAfterSaleCase afterSaleCase = distAfterSaleCaseMapper.selectById(caseId);
        if (afterSaleCase == null) throw new IllegalArgumentException("售后通知对应案件不存在: " + caseId);
        CarOrder order = afterSaleCase.getCarOrderId() == null ? null : distOrderMapper.selectById(afterSaleCase.getCarOrderId());
        Long customerUserId = order == null ? afterSaleCase.getUserId() : order.getCustomerUserId(); DistUser customer = customerUserId == null ? null : distUserService.getById(customerUserId);
        salesmanBusinessNotificationService.dispatchAfterSaleNotificationFromOutbox(afterSaleCase, order, customer, eventCode, statusLabel);
        if (payload.path("autoComplete").asBoolean(false)) {
            String outId = "created".equals(eventCode) ? "after-sale-created:" + caseId : "after-sale-status:" + caseId + ":" + eventCode;
            distMessageNotifyService.processBackendSceneNotificationFromOutbox("after_sale", outId, "completed", "售后后台处理已完成");
        }
    }
}
