package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 维保、救援等服务订单的统一通知编排层。
 *
 * <p>业务服务只在状态真实变更后写入 Outbox；本服务在异步消费阶段统一生成业务员个人消息、
 * 门店消息和售后部门待办。事件键包含订单类型、订单 ID 和业务动作，既允许同一订单产生完整
 * 状态轨迹，又能阻止接口重试或多实例消费生成重复消息。</p>
 */
@Service
@RequiredArgsConstructor
public class ServiceOrderNotificationService {

    public static final String EVENT_TYPE = "SERVICE_ORDER_NOTIFICATION";
    public static final String TYPE_MAINTENANCE = "maintenance";
    public static final String TYPE_RESCUE = "rescue";

    private static final String SCENE_AFTER_SALE = "after_sale";

    private final BusinessOutboxService outboxService;
    private final DistBusinessAttributionSnapshotService attributionSnapshotService;
    private final SalesmanBusinessNotificationService salesmanNotificationService;
    private final DistMessageNotifyService messageNotifyService;
    private final ObjectMapper objectMapper;

    public void appendMaintenanceEvent(DistMaintenanceOrder order, String eventCode, String statusLabel,
                                       boolean terminal, String... previousEventCodes) {
        if (order == null) {
            return;
        }
        append(TYPE_MAINTENANCE, order.getId(), order.getOrderNo(), order.getUserId(), order.getStoreId(),
            order.getContactName(), eventCode, statusLabel, terminal, previousEventCodes);
    }

    public void appendRescueEvent(DistRescueOrder order, String eventCode, String statusLabel,
                                  boolean terminal, String... previousEventCodes) {
        if (order == null) {
            return;
        }
        append(TYPE_RESCUE, order.getId(), order.getOrderNo(), order.getUserId(), order.getStoreId(),
            order.getContactName(), eventCode, statusLabel, terminal, previousEventCodes);
    }

    private void append(String serviceType, Long orderId, String orderNo, Long ownerUserId, Long storeId,
                        String customerName, String eventCode, String statusLabel, boolean terminal,
                        String... previousEventCodes) {
        if (orderId == null || StringUtils.isEmpty(eventCode) || StringUtils.isEmpty(statusLabel)) {
            throw new ServiceException("服务订单通知缺少订单、事件或状态信息");
        }
        OwnerSalesmanAttributionService.ResolvedAttribution attribution =
            attributionSnapshotService.findOwnerSalesmanAttribution(ownerUserId);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("serviceType", serviceType);
        payload.put("serviceOrderId", orderId);
        payload.put("serviceNo", orderNo);
        payload.put("ownerUserId", ownerUserId);
        payload.put("salesmanUserId", attribution == null ? null : attribution.salesmanUserId());
        payload.put("storeId", storeId == null && attribution != null ? attribution.storeId() : storeId);
        payload.put("customerName", customerName);
        payload.put("eventCode", eventCode);
        payload.put("statusLabel", statusLabel);
        payload.put("terminal", terminal);
        payload.put("previousOutIds", previousOutIds(serviceType, orderId, previousEventCodes));

        outboxService.append(serviceType + "_order", orderId, EVENT_TYPE,
            EVENT_TYPE + ":" + serviceType + ":" + orderId + ":" + eventCode, payload);
    }

    /**
     * Outbox 消费入口。先发布当前阶段，再关闭明确列出的前序阶段；重试时当前 outId 不在关闭列表中，
     * 因此不会出现“重复消费把当前待办也关闭”的问题。终态最后关闭当前阶段和全部前序阶段。
     */
    public void dispatchFromOutbox(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        String serviceType = payload.path("serviceType").asText(null);
        long orderId = payload.path("serviceOrderId").asLong(0L);
        String eventCode = payload.path("eventCode").asText(null);
        String statusLabel = payload.path("statusLabel").asText(null);
        if ((!TYPE_MAINTENANCE.equals(serviceType) && !TYPE_RESCUE.equals(serviceType))
            || orderId <= 0L || StringUtils.isEmpty(eventCode) || StringUtils.isEmpty(statusLabel)) {
            throw new ServiceException("服务订单通知事件缺少订单类型、订单、事件或状态信息");
        }

        String currentOutId = outId(serviceType, orderId, eventCode);
        salesmanNotificationService.dispatchServiceOrderNotificationFromOutbox(
            serviceType,
            orderId,
            payload.path("serviceNo").asText("-"),
            nullableLong(payload.get("salesmanUserId")),
            nullableLong(payload.get("storeId")),
            payload.path("customerName").asText("-"),
            eventCode,
            statusLabel
        );

        JsonNode previousOutIds = payload.path("previousOutIds");
        if (previousOutIds.isArray()) {
            for (JsonNode previousOutId : previousOutIds) {
                String value = previousOutId.asText(null);
                if (StringUtils.isNotEmpty(value) && !currentOutId.equals(value)) {
                    messageNotifyService.processBackendSceneNotificationFromOutbox(
                        SCENE_AFTER_SALE, value, "completed", "服务订单已进入后续阶段");
                }
            }
        }
        if (payload.path("terminal").asBoolean(false)) {
            messageNotifyService.processBackendSceneNotificationFromOutbox(
                SCENE_AFTER_SALE, currentOutId, "completed", "服务订单流程已结束");
        }
    }

    public static String outId(String serviceType, Long orderId, String eventCode) {
        return serviceType + "-order:" + orderId + ":" + eventCode;
    }

    private List<String> previousOutIds(String serviceType, Long orderId, String... eventCodes) {
        List<String> result = new ArrayList<>();
        if (eventCodes == null) {
            return result;
        }
        for (String eventCode : eventCodes) {
            if (StringUtils.isNotEmpty(eventCode)) {
                result.add(outId(serviceType, orderId, eventCode));
            }
        }
        return result;
    }

    private Long nullableLong(JsonNode node) {
        return node == null || node.isNull() || !node.canConvertToLong() ? null : node.longValue();
    }
}
