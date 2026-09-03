package com.ruoyi.backend.mq;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** 在启动阶段校验消费者名称与事件归属，防止未知事件被静默确认。 */
@Component
@RequiredArgsConstructor
public class BusinessEventHandlerRegistry {
    private final Collection<BusinessEventHandler> handlers;
    private final DistMqProperties properties;
    private final Map<String, BusinessEventHandler> handlersByConsumer = new LinkedHashMap<>();

    @PostConstruct
    public void validateAndRegister() {
        for (BusinessEventHandler handler : handlers) {
            if (handler.consumerName() == null || handler.consumerName().isBlank()) {
                throw new IllegalStateException("业务事件消费者名称不能为空");
            }
            if (handlersByConsumer.putIfAbsent(handler.consumerName(), handler) != null) {
                throw new IllegalStateException("业务事件消费者名称重复: " + handler.consumerName());
            }
            Set<String> expected = BusinessEventRouting.eventTypes(handler.consumerName());
            if (!expected.equals(handler.supportedEventTypes())) {
                throw new IllegalStateException("业务事件消费者注册清单不一致: " + handler.consumerName());
            }
        }
        for (String consumerName : BusinessEventRouting.consumerNames()) {
            if (!handlersByConsumer.containsKey(consumerName)) {
                throw new IllegalStateException("缺少业务事件消费者: " + consumerName);
            }
        }
        for (String eventType : BusinessEventRouting.allKnownEventTypes()) {
            if (BusinessEventRouting.legacyOnlyEventTypes().contains(eventType)) {
                continue;
            }
            boolean handled = handlersByConsumer.values().stream()
                .anyMatch(handler -> handler.supportedEventTypes().contains(eventType));
            if (!handled) {
                throw new IllegalStateException("已声明业务事件没有责任域消费者: " + eventType);
            }
        }
        validateMigratedEventTypes();
    }

    /** 灰度集合必须在启动时一次性校验，避免拼写错误让旧链路跳过事件而 MQ Relay 也无法发布。 */
    private void validateMigratedEventTypes() {
        Set<String> migrated = properties.getMigratedEventTypes();
        if (migrated == null || migrated.isEmpty()) {
            return;
        }
        // 默认配置允许 RabbitMQ 完全关闭；此时迁移集合仅作为预置值，旧 Outbox 仍负责消费。
        // 只有实际启用 MQ 发布链路时才校验迁移配置，避免无 Broker 的本地部署启动失败。
        if (!properties.isEnabled() && !properties.isPublisherEnabled()) {
            return;
        }
        if (!properties.isEnabled() || !properties.isPublisherEnabled()) {
            throw new IllegalStateException("配置了 dist.mq.migrated-event-types，但 RabbitMQ 发布器未启用");
        }
        if (migrated.stream().anyMatch(eventType ->
            BusinessEventTypes.PAYMENT_COMPLETED.equals(eventType)
                || BusinessEventTypes.PAYMENT_REFUNDED.equals(eventType))
            && !properties.isConsumerEnabled()) {
            throw new IllegalStateException("迁移支付事件时必须启用 dist.mq.consumer-enabled，避免配件利润和佣金台账无人消费");
        }
        // 技师服务量属于需要及时落库的档案投影。publisher-only 模式虽然会保留 RabbitMQ 消息，
        // 但在消费者长期关闭期间会让 service_count 等快照停留在旧值，违背订单完成后的维护口径。
        // 因此这三类完成事件一旦迁移，必须同时启动其消费者；其他事件仍可保留发布链路验证能力。
        boolean technicianPerformanceMigrated = migrated.stream()
            .anyMatch(BusinessEventRouting.technicianPerformanceEventTypes()::contains);
        if (technicianPerformanceMigrated && !properties.isConsumerEnabled()) {
            throw new IllegalStateException("迁移技师服务完成事件时必须启用 dist.mq.consumer-enabled，"
                + "避免技师累计服务量投影长期滞后");
        }
        for (String eventType : migrated) {
            if (BusinessEventRouting.legacyOnlyEventTypes().contains(eventType)) {
                throw new IllegalStateException("事件暂未具备 RabbitMQ 责任域，只能由旧链路处理: " + eventType);
            }
            if (!BusinessEventRouting.allKnownEventTypes().contains(eventType)) {
                throw new IllegalStateException("迁移事件类型未注册，拒绝启动: " + eventType);
            }
            boolean handled = handlersByConsumer.values().stream()
                .anyMatch(handler -> handler.supportedEventTypes().contains(eventType));
            if (!handled) {
                throw new IllegalStateException("迁移事件类型没有 RabbitMQ 消费责任域: " + eventType);
            }
            for (String requiredEventType : BusinessEventRouting.requiredMigratedEventTypes(eventType)) {
                if (!migrated.contains(requiredEventType)) {
                    throw new IllegalStateException("迁移事件类型 " + eventType
                        + " 时必须同时迁移派生事件: " + requiredEventType);
                }
            }
        }
    }

    public BusinessEventHandler getRequiredHandler(String consumerName, String eventType) {
        BusinessEventHandler handler = handlersByConsumer.get(consumerName);
        if (handler == null || !handler.supportedEventTypes().contains(eventType)) {
            throw new IllegalArgumentException("未注册的 RabbitMQ 事件消费者或事件类型: " + consumerName + "/" + eventType);
        }
        return handler;
    }
}
