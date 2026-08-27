package com.ruoyi.backend.mq;

/** 当前事件正由其他应用实例在未过期租约内处理，调用方应短暂延后而不是重复执行业务副作用。 */
public class BusinessEventProcessingException extends RuntimeException {
    public BusinessEventProcessingException(String eventId, String consumerName) {
        super("业务事件正在由其他实例处理: " + eventId + "/" + consumerName);
    }
}
