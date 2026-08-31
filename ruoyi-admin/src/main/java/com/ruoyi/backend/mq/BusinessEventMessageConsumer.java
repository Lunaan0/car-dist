package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * RabbitMQ 手动确认消费者入口。
 *
 * <p>每个队列只映射一个稳定责任域名称。处理成功后才 ACK；失败先持久化失败台账，再投递该责任域
 * 专属的延迟重试或最终 DLQ。因为成功台账和业务副作用在同一数据库事务中，ACK 前崩溃也不会造成
 * 重复业务结果。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "dist.mq", name = {"enabled", "consumer-enabled"}, havingValue = "true")
public class BusinessEventMessageConsumer {
    private static final int MAX_DIAGNOSTIC_BODY_LENGTH = 2000;

    private final ObjectMapper objectMapper;
    private final BusinessEventHandlerRegistry handlerRegistry;
    private final BusinessEventConsumeLogService consumeLogService;
    private final BusinessEventPublisher publisher;
    private final DistMqProperties properties;
    private final BusinessEventMalformedMessageService malformedMessageService;

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.ORDER_WORKFLOW_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeOrderWorkflow(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.ORDER_WORKFLOW);
    }

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.FINANCE_LEDGER_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeFinanceLedger(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.FINANCE_LEDGER);
    }

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.REFERRAL_REWARD_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeReferralReward(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.REFERRAL_REWARD);
    }

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.INCOME_PROJECTION_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeIncomeProjection(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.INCOME_PROJECTION);
    }

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.NOTIFICATION_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeNotification(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.NOTIFICATION);
    }

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.AFTERSALE_MAINTENANCE_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeAfterSaleMaintenance(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.AFTERSALE_MAINTENANCE);
    }

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.CONTRACT_INTEGRATION_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeContractIntegration(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.CONTRACT_INTEGRATION);
    }

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.TECHNICIAN_PERFORMANCE_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeTechnicianPerformance(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.TECHNICIAN_PERFORMANCE);
    }

    @RabbitListener(queues = RabbitMqBusinessEventConfiguration.OBJECT_STORAGE_MAINTENANCE_QUEUE,
        containerFactory = "businessEventRabbitListenerContainerFactory")
    public void consumeObjectStorageMaintenance(Message message, Channel channel) throws Exception {
        consume(message, channel, BusinessEventRouting.OBJECT_STORAGE_MAINTENANCE);
    }

    private void consume(Message message, Channel channel, String consumerName) throws Exception {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String messageId = message.getMessageProperties().getMessageId();
        BusinessEventEnvelope event;
        try {
            event = objectMapper.readValue(message.getBody(), BusinessEventEnvelope.class);
            if (event.getEventId() == null || event.getEventId().isBlank()) {
                throw new IllegalArgumentException("RabbitMQ 业务事件缺少 eventId");
            }
            BusinessEventHandler handler = handlerRegistry.getRequiredHandler(consumerName, event.getEventType());
            BusinessEventConsumeLogService.AggregateSequenceState sequenceState =
                consumeLogService.checkAggregateSequence(event, consumerName);
            if (sequenceState.status() == BusinessEventConsumeLogService.SequenceStatus.WAITING) {
                deferForAggregateSequence(event, consumerName, messageId, deliveryTag, channel, sequenceState.predecessorEventId());
                return;
            }
            if (sequenceState.status() == BusinessEventConsumeLogService.SequenceStatus.BLOCKED_BY_DEAD_LETTER) {
                deadLetterForAggregateSequence(event, consumerName, messageId, deliveryTag, channel, sequenceState.predecessorEventId());
                return;
            }
            boolean manualRetry = Boolean.TRUE.equals(message.getMessageProperties().getHeaders().get("x-business-manual-retry"));
            consumeLogService.consumeOnce(event, handler, messageId, manualRetry);
            channel.basicAck(deliveryTag, false);
        } catch (BusinessEventProcessingException processingException) {
            deferProcessingLease(eventFromBestEffort(message), consumerName, deliveryTag, channel, processingException);
        } catch (BusinessEventClaimedProcessingException claimedProcessing) {
            handleClaimedProcessing(eventFromBestEffort(message), consumerName, messageId,
                claimedProcessing.getClaimToken(), claimedProcessing, message, channel, deliveryTag);
        } catch (BusinessEventClaimedFailureException claimedFailure) {
            handleFailure(eventFromBestEffort(message), consumerName, messageId, claimedFailure.getClaimToken(),
                claimedFailure, message, channel, deliveryTag);
        } catch (Exception exception) {
            // 不应 ACK 未知事件；其原始正文和异常会进入责任域 DLQ，供管理员核对后人工重试。
            handleFailure(eventFromBestEffort(message), consumerName, messageId, null, exception, message, channel, deliveryTag);
        }
    }

    /** 前序关键事件尚未完成时，仅延后本事件，不把正常的顺序等待计为消费失败。 */
    private void deferForAggregateSequence(BusinessEventEnvelope event, String consumerName, String messageId,
                                           long deliveryTag, Channel channel, String predecessorEventId) throws Exception {
        String reason = "前序事件尚未成功消费: " + predecessorEventId;
        BusinessEventConsumeClaimService.ConsumeClaimResult claim =
            consumeLogService.tryClaimForDeferral(event, consumerName, messageId);
        if (claim.decision() == BusinessEventConsumeClaimService.ConsumeDecision.ALREADY_SUCCEEDED
            || claim.decision() == BusinessEventConsumeClaimService.ConsumeDecision.ALREADY_DEAD_LETTERED) {
            channel.basicAck(deliveryTag, false);
            return;
        }
        if (claim.decision() == BusinessEventConsumeClaimService.ConsumeDecision.IN_PROGRESS) {
            deferProcessingLease(event, consumerName, deliveryTag, channel,
                new BusinessEventProcessingException(event.getEventId(), consumerName));
            return;
        }
        try {
            if (!consumeLogService.markDeferred(event, consumerName, messageId, claim.claimToken(), reason,
                properties.getProcessingLeaseRetryDelayMs())) {
                channel.basicNack(deliveryTag, false, true);
                return;
            }
            publisher.publishRetry(event, consumerName, properties.getProcessingLeaseRetryDelayMs());
            if (!consumeLogService.releaseFailedLease(event.getEventId(), consumerName, claim.claimToken())) {
                channel.basicNack(deliveryTag, false, true);
                return;
            }
            channel.basicAck(deliveryTag, false);
            log.info("关键业务事件等待前序事件，consumer={}, eventId={}, predecessorEventId={}",
                consumerName, event.getEventId(), predecessorEventId);
        } catch (Exception publishException) {
            log.error("关键业务事件顺序等待重试发布失败，原消息将重新入队，consumer={}, eventId={}",
                consumerName, event.getEventId(), publishException);
            channel.basicNack(deliveryTag, false, true);
        }
    }

    /** 前序关键事件已进入最终死信，后序事件也必须进入人工处置，禁止制造不完整台账或收益。 */
    private void deadLetterForAggregateSequence(BusinessEventEnvelope event, String consumerName, String messageId,
                                                long deliveryTag, Channel channel, String predecessorEventId) throws Exception {
        String reason = "前序事件已进入消费者死信，后序事件等待人工按聚合顺序重试: " + predecessorEventId;
        BusinessEventConsumeClaimService.ConsumeClaimResult claim =
            consumeLogService.tryClaimForDeferral(event, consumerName, messageId);
        if (claim.decision() == BusinessEventConsumeClaimService.ConsumeDecision.ALREADY_SUCCEEDED
            || claim.decision() == BusinessEventConsumeClaimService.ConsumeDecision.ALREADY_DEAD_LETTERED) {
            channel.basicAck(deliveryTag, false);
            return;
        }
        if (claim.decision() == BusinessEventConsumeClaimService.ConsumeDecision.IN_PROGRESS) {
            deferProcessingLease(event, consumerName, deliveryTag, channel,
                new BusinessEventProcessingException(event.getEventId(), consumerName));
            return;
        }
        try {
            if (!consumeLogService.markDeferred(event, consumerName, messageId, claim.claimToken(), reason, 0L)) {
                channel.basicNack(deliveryTag, false, true);
                return;
            }
            publisher.publishDeadLetter(event, consumerName, reason);
            if (!consumeLogService.markDeadLetter(event.getEventId(), consumerName, claim.claimToken(), reason)) {
                channel.basicNack(deliveryTag, false, true);
                return;
            }
            channel.basicAck(deliveryTag, false);
            log.error("关键业务事件因前序死信进入 DLQ，consumer={}, eventId={}, predecessorEventId={}",
                consumerName, event.getEventId(), predecessorEventId);
        } catch (Exception publishException) {
            log.error("关键业务事件顺序死信发布失败，原消息将重新入队，consumer={}, eventId={}",
                consumerName, event.getEventId(), publishException);
            channel.basicNack(deliveryTag, false, true);
        }
    }

    /**
     * 另一实例正在有效租约内处理同一事件时，不能把它算作业务失败或消耗重试次数。
     * 这里将重复投递延后，等待原处理提交成功或其租约到期后再接管。
     */
    private void deferProcessingLease(BusinessEventEnvelope event, String consumerName, long deliveryTag, Channel channel,
                                      BusinessEventProcessingException exception) throws Exception {
        if (event == null || event.getEventId() == null || event.getEventId().isBlank()) {
            channel.basicNack(deliveryTag, false, true);
            return;
        }
        try {
            publisher.publishRetry(event, consumerName, properties.getProcessingLeaseRetryDelayMs());
            channel.basicAck(deliveryTag, false);
            log.info("业务事件已有有效处理租约，已短暂延后，consumer={}, eventId={}", consumerName, event.getEventId());
        } catch (Exception publishException) {
            log.error("处理租约等待消息发布失败，原消息将重新入队，consumer={}, eventId={}", consumerName, event.getEventId(), publishException);
            channel.basicNack(deliveryTag, false, true);
        }
    }

    /**
     * Handler 在当前租约内主动要求顺序延后。先 CAS 释放业务处理状态，再发布定向延迟消息；
     * 发布失败时不 ACK 原消息，避免 RabbitMQ 或发布确认异常造成事件丢失。
     */
    private void handleClaimedProcessing(BusinessEventEnvelope event, String consumerName, String messageId,
                                          String claimToken, BusinessEventClaimedProcessingException exception,
                                          Message message, Channel channel, long deliveryTag) throws Exception {
        if (event == null || event.getEventId() == null || event.getEventId().isBlank() || claimToken == null) {
            handleFailure(event, consumerName, messageId, null, exception, message, channel, deliveryTag);
            return;
        }
        String reason = exception.getMessage();
        try {
            if (!consumeLogService.markDeferred(event, consumerName, messageId, claimToken, reason,
                properties.getProcessingLeaseRetryDelayMs())) {
                // token 不匹配表示本实例已经失去租约，不能覆盖接管实例的台账。
                channel.basicNack(deliveryTag, false, true);
                return;
            }
            publisher.publishRetry(event, consumerName, properties.getProcessingLeaseRetryDelayMs());
            if (!consumeLogService.releaseFailedLease(event.getEventId(), consumerName, claimToken)) {
                channel.basicNack(deliveryTag, false, true);
                return;
            }
            channel.basicAck(deliveryTag, false);
            log.info("业务事件处理需要等待，已按当前消费者延后重试，consumer={}, eventId={}",
                consumerName, event.getEventId());
        } catch (Exception publishException) {
            log.error("业务事件处理延后消息发布失败，原消息将重新入队，consumer={}, eventId={}",
                consumerName, event.getEventId(), publishException);
            channel.basicNack(deliveryTag, false, true);
        }
    }

    private void handleFailure(BusinessEventEnvelope event, String consumerName, String messageId, String claimToken, Exception exception, Message message,
                               Channel channel, long deliveryTag) throws Exception {
        if (event == null || event.getEventId() == null || event.getEventId().isBlank()) {
            log.error("无法解析 RabbitMQ 业务事件，消费者={}，正文={}", consumerName,
                abbreviate(new String(message.getBody(), StandardCharsets.UTF_8), MAX_DIAGNOSTIC_BODY_LENGTH), exception);
            malformedMessageService.record(consumerName, messageId, message.getMessageProperties().getReceivedRoutingKey(),
                message.getMessageProperties().getConsumerQueue(), message.getBody(), exception.getMessage());
            // 解析失败没有可用 eventId，拒绝后由主队列 DLX 保存原始消息供人工排查。
            channel.basicReject(deliveryTag, false);
            return;
        }
        if (claimToken == null) {
            // 已能解析但路由/注册非法的消息同样不能无限 requeue，也必须有应用侧诊断。
            malformedMessageService.record(consumerName, messageId, message.getMessageProperties().getReceivedRoutingKey(),
                message.getMessageProperties().getConsumerQueue(), message.getBody(), exception.getMessage());
            channel.basicReject(deliveryTag, false);
            return;
        }
        int retryCount = consumeLogService.markFailure(event, consumerName, messageId, claimToken, exception.getMessage());
        if (retryCount < 0) {
            // 令牌失效说明其他实例已经接管或完成，当前投递不能 ACK，也不得覆盖其状态。
            channel.basicNack(deliveryTag, false, true);
            return;
        }
        try {
            if (retryCount <= properties.getConsumerMaxRetryCount()) {
                publisher.publishRetry(event, consumerName, properties.retryDelayMsFor(retryCount));
                if (!consumeLogService.releaseFailedLease(event.getEventId(), consumerName, claimToken)) {
                    channel.basicNack(deliveryTag, false, true);
                    return;
                }
                channel.basicAck(deliveryTag, false);
                log.warn("业务事件消费失败，已进入延迟重试，consumer={}, eventId={}, retry={}, delayMs={}",
                    consumerName, event.getEventId(), retryCount, properties.retryDelayMsFor(retryCount), exception);
            } else {
                publisher.publishDeadLetter(event, consumerName, exception.getMessage());
                if (!consumeLogService.markDeadLetter(event.getEventId(), consumerName, claimToken, exception.getMessage())) {
                    channel.basicNack(deliveryTag, false, true);
                    return;
                }
                channel.basicAck(deliveryTag, false);
                log.error("业务事件消费达到重试上限，已进入 DLQ，consumer={}, eventId={}", consumerName, event.getEventId(), exception);
            }
        } catch (Exception publishException) {
            // 重试或死信再次发布失败时不确认原消息，避免 RabbitMQ 故障期间丢失已经失败的业务事件。
            log.error("业务事件失败后的补偿发布失败，原消息将重新入队，consumer={}, eventId={}", consumerName, event.getEventId(), publishException);
            channel.basicNack(deliveryTag, false, true);
        }
    }

    private BusinessEventEnvelope eventFromBestEffort(Message message) {
        try {
            return objectMapper.readValue(message.getBody(), BusinessEventEnvelope.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
