package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.JsonNode;
import com.ruoyi.backend.service.AgentWorkPlanPhotoCleanupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 对象存储维护责任域。
 *
 * <p>删除请求仅能引用业务表已登记的对象键。处理失败抛出异常，由消费台账和定向重试恢复，
 * 不允许业务事务提交后以 best-effort 方式静默丢弃。</p>
 */
@Component
@RequiredArgsConstructor
public class ObjectStorageMaintenanceBusinessEventHandler implements BusinessEventHandler {

    private final AgentWorkPlanPhotoCleanupService agentWorkPlanPhotoCleanupService;

    @Override
    public String consumerName() {
        return BusinessEventRouting.OBJECT_STORAGE_MAINTENANCE;
    }

    @Override
    public Set<String> supportedEventTypes() {
        return BusinessEventRouting.eventTypes(consumerName());
    }

    @Override
    public void handle(BusinessEventEnvelope envelope) throws Exception {
        if (!"OBJECT_STORAGE_CLEANUP_REQUESTED".equals(envelope.getEventType())) {
            throw new IllegalArgumentException("未注册的对象存储维护事件: " + envelope.getEventType());
        }
        JsonNode payload = envelope.getPayload();
        if (payload == null) {
            throw new IllegalArgumentException("对象存储清理事件正文为空");
        }
        long planId = payload.path("planId").asLong(0L);
        if (planId <= 0L) {
            throw new IllegalArgumentException("对象存储清理事件缺少工作计划 ID");
        }
        List<String> retainedKeys = new ArrayList<>();
        JsonNode keys = payload.path("retainedKeys");
        if (keys.isArray()) {
            keys.forEach(key -> retainedKeys.add(key.asText()));
        }
        agentWorkPlanPhotoCleanupService.cleanup(planId, retainedKeys);
    }
}
