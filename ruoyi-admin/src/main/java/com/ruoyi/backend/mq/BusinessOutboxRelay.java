package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.service.BusinessOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 仅承担 Outbox 到 RabbitMQ 的可靠中继，不再编排财务、分佣、通知等业务逻辑。
 *
 * <p>核心业务事务提交后才可读取事件；RabbitMQ 不可用时 markRetry 让事件留在本地数据库中等待补发，
 * 因而下单、支付回调等接口不会因代理故障而失败。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BusinessOutboxRelay {
    private final BusinessOutboxService outboxService;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<BusinessEventPublisher> publisherProvider;
    private final DistMqProperties properties;

    @Scheduled(fixedDelayString = "${dist.mq.relay-fixed-delay-ms:3000}")
    public void relayPendingEvents() {
        // publisher-only 是上线验证阶段的必要模式；消费者是否启用不能阻止 Relay 获得 Publisher Confirm。
        if (!properties.isEnabled() || !properties.isPublisherEnabled()) {
            return;
        }
        Set<String> relayEventTypes = properties.getRelayEventTypes();
        if (relayEventTypes.isEmpty()) {
            return;
        }
        BusinessEventPublisher publisher = publisherProvider.getIfAvailable();
        if (publisher == null) {
            log.warn("RabbitMQ Outbox Relay 已启用但发布器不可用，事件将继续保留在 Outbox");
            return;
        }
        List<BusinessOutbox> events = outboxService.listMqPending(100, relayEventTypes);
        for (BusinessOutbox event : events) {
            if (!BusinessEventRouting.allKnownEventTypes().contains(event.getEventType())
                || BusinessEventRouting.legacyOnlyEventTypes().contains(event.getEventType())) {
                log.error("拒绝发布未注册业务事件，eventId={}, eventType={}", event.getEventId(), event.getEventType());
                String claimToken = outboxService.tryClaimForMq(event.getId());
                if (claimToken != null) {
                    outboxService.markMqDeadLetter(event.getId(), claimToken,
                        "事件未注册或仍属于 legacy-only 责任域: " + event.getEventType());
                }
                continue;
            }
            String claimToken = outboxService.tryClaimForMq(event.getId());
            if (claimToken == null) {
                continue;
            }
            try {
                publisher.publish(BusinessEventEnvelope.fromOutbox(event, objectMapper));
                if (!outboxService.markMqPublished(event.getId(), claimToken)) {
                    log.warn("Outbox 发布确认后状态更新失败，eventId={}", event.getEventId());
                }
            } catch (Exception exception) {
                if (!outboxService.markMqRetry(event.getId(), claimToken, exception.getMessage())) {
                    log.warn("Outbox 发布失败状态未更新（租约已失效），eventId={}", event.getEventId());
                }
                log.error("Outbox 投递 RabbitMQ 失败，eventId={}", event.getEventId(), exception);
            }
        }
    }
}
