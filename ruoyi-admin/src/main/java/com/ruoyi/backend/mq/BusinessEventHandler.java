package com.ruoyi.backend.mq;

import java.util.Set;

/** 单一业务责任域的事件处理器。 */
public interface BusinessEventHandler {
    /** 消费者名称是消费幂等键的一部分，发布后必须保持稳定。 */
    String consumerName();

    /** 当前消费者明确承担副作用的事件类型。 */
    Set<String> supportedEventTypes();

    /** 在本地事务中执行业务副作用。 */
    void handle(BusinessEventEnvelope event) throws Exception;
}