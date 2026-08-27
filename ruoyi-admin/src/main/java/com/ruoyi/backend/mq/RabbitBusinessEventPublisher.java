package com.ruoyi.backend.mq;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.UUID;

/** 只有收到 RabbitMQ Publisher Confirm 且未发生 mandatory return 时才视为发布成功。 */
@Component
@RequiredArgsConstructor
// 消费者的失败补偿、顺序延后和死信投递也需要该发布器；Outbox 是否发布仍由 Relay 的 publisher-enabled 独立控制。
@ConditionalOnProperty(prefix = "dist.mq", name = "enabled", havingValue = "true")
public class RabbitBusinessEventPublisher implements BusinessEventPublisher {
    private final RabbitTemplate rabbitTemplate;
    private final DistMqProperties properties;
    private final RabbitPublicationReturnTracker returnTracker;

    @Override
    public void publish(BusinessEventEnvelope event) {
        send(RabbitMqBusinessEventConfiguration.BUSINESS_EXCHANGE, BusinessEventRouting.routingKey(event), event, null);
    }

    @Override
    public void publishRetry(BusinessEventEnvelope event, String consumerName, long retryDelayMs) {
        validateConsumerName(consumerName);
        send(RabbitMqBusinessEventConfiguration.RETRY_EXCHANGE, consumerName, event,
            message -> {
                message.getMessageProperties().setExpiration(String.valueOf(Math.max(0L, retryDelayMs)));
                message.getMessageProperties().setHeader("x-business-retry-consumer", consumerName);
                return message;
            });
    }

    @Override
    public void publishToConsumer(BusinessEventEnvelope event, String consumerName) {
        validateConsumerName(consumerName);
        send(RabbitMqBusinessEventConfiguration.DELIVERY_EXCHANGE, consumerName, event,
            message -> {
                message.getMessageProperties().setHeader("x-business-manual-retry", true);
                return message;
            });
    }

    @Override
    public void publishDeadLetter(BusinessEventEnvelope event, String consumerName, String reason) {
        validateConsumerName(consumerName);
        send(RabbitMqBusinessEventConfiguration.DEAD_LETTER_EXCHANGE, "dead." + consumerName, event,
            message -> {
                message.getMessageProperties().setHeader("x-business-last-error", abbreviate(reason, 2000));
                return message;
            });
    }

    private void send(String exchange, String routingKey, BusinessEventEnvelope event, MessagePostProcessor postProcessor) {
        String publicationId = event.getEventId() + ":" + exchange + ":" + routingKey + ":" + UUID.randomUUID();
        returnTracker.begin(publicationId);
        try {
            CorrelationData correlationData = new CorrelationData(publicationId);
            rabbitTemplate.convertAndSend(exchange, routingKey, event,
                message -> prepareMessage(message, event, correlationData.getId(), postProcessor), correlationData);
            CorrelationData.Confirm confirm = correlationData.getFuture()
                .get(properties.getPublisherConfirmTimeoutMs(), TimeUnit.MILLISECONDS);
            if (!confirm.isAck()) {
                throw new IllegalStateException("RabbitMQ 发布被拒绝: " + confirm.getReason());
            }
            // Return 与 Confirm 的回调线程独立；等待一个结算窗口后再判断 mandatory return，
            // 避免 Return 尚未回写时把“无 binding”错误标记为成功。
            Thread.sleep(Math.max(1L, properties.getPublisherReturnSettlementMs()));
            String returnReason = returnTracker.get(correlationData.getId());
            if (correlationData.getReturned() != null || returnReason != null) {
                throw new IllegalStateException("RabbitMQ 无匹配路由: " + (returnReason == null ? "returned" : returnReason));
            }
        } catch (Exception exception) {
            throw new IllegalStateException("RabbitMQ 业务事件发布失败: " + event.getEventId(), exception);
        } finally {
            // Confirm、Return 或网络异常的任何路径都必须释放本次独立发布关联号。
            returnTracker.remove(publicationId);
        }
    }

    private Message prepareMessage(Message message, BusinessEventEnvelope event, String publicationId, MessagePostProcessor postProcessor) {
        message.getMessageProperties().setMessageId(event.getEventId());
        message.getMessageProperties().setCorrelationId(event.getEventId());
        message.getMessageProperties().setHeader("x-publication-id", publicationId);
        message.getMessageProperties().setType(event.getEventType());
        message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        message.getMessageProperties().setHeader("x-aggregate-type", event.getAggregateType());
        message.getMessageProperties().setHeader("x-aggregate-id", event.getAggregateId());
        message.getMessageProperties().setHeader("x-aggregate-sequence", event.getAggregateSequence());
        return postProcessor == null ? message : postProcessor.postProcessMessage(message);
    }

    private void validateConsumerName(String consumerName) {
        if (!BusinessEventRouting.consumerNames().contains(consumerName)) {
            throw new IllegalArgumentException("未知 RabbitMQ 责任域消费者: " + consumerName);
        }
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
