package com.ruoyi.backend.mq;

/**
 * 业务事件发布抽象。
 *
 * <p>业务代码只写本地 Outbox；只有 Relay 调用初始发布接口。消费者失败后的定向重试、最终死信
 * 以及人工重试也统一经由该接口完成，避免把某一个消费者的失败事件再次广播给全部责任域。</p>
 */
public interface BusinessEventPublisher {
    /** 将 Outbox 事件首次发布到业务 Topic Exchange，由各责任域独立接收。 */
    void publish(BusinessEventEnvelope event);

    /**
     * 仅将失败事件投递到指定消费者的延迟重试队列。
     *
     * @param retryDelayMs 本次重试前的延迟；由消费失败次数决定，不能使用固定立即重试。
     */
    void publishRetry(BusinessEventEnvelope event, String consumerName, long retryDelayMs);

    /** 仅向指定消费者的主队列投递，用于人工重试其最终死信。 */
    void publishToConsumer(BusinessEventEnvelope event, String consumerName);

    /** 向指定消费者的最终死信队列保存原始事件与最后失败原因。 */
    void publishDeadLetter(BusinessEventEnvelope event, String consumerName, String reason);
}
