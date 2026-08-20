package com.ruoyi.agent.model.event;

import com.ruoyi.agent.model.vo.HumanCustomerMessageVo;
import com.ruoyi.agent.model.vo.HumanCustomerSessionVo;

/**
 * 人工客服会话提交后的领域事件。
 *
 * <p>业务服务只负责持久化会话事实并发布事件；WebSocket 通知由独立监听器在事务提交后完成，
 * 避免客户端先看到“已接入”而数据库事务最终回滚。</p>
 */
public record HumanCustomerSessionEvent(
    Type type,
    HumanCustomerSessionVo session,
    HumanCustomerMessageVo message
) {
    public enum Type {
        CREATED,
        ACCEPTED,
        UPDATED,
        MESSAGE_CREATED,
        CLOSED,
        POOL_CHANGED
    }
}
