package com.ruoyi.agent.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.agent.model.event.HumanCustomerSessionEvent;
import com.ruoyi.agent.model.vo.HumanCustomerSessionVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 人工客服会话状态的 WebSocket 通知出口。 */
@Component
@RequiredArgsConstructor
public class HumanCustomerRealtimeNotifier {

    private final HumanCustomerSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    /**
     * 仅在会话事务已经提交后调用。消息内容仍由数据库保存为最终事实，实时通知只用于让在线端立即刷新状态。
     */
    public void notify(HumanCustomerSessionEvent event) {
        if (event == null || event.session() == null) {
            return;
        }
        HumanCustomerSessionVo session = event.session();
        switch (event.type()) {
            case CREATED -> notifyCreated(session);
            case ACCEPTED -> notifyStatus("session_status", session, event.message());
            case UPDATED -> notifyUpdated(session);
            case MESSAGE_CREATED -> notifyMessage(session, event.message());
            case CLOSED -> notifyStatus("session_closed", session, event.message());
            case POOL_CHANGED -> notifyPoolChanged(session);
            default -> {
                // 枚举值均在当前类显式处理，保留分支用于未来增加事件时避免错误广播。
            }
        }
    }

    private void notifyCreated(HumanCustomerSessionVo session) {
        String payload = event("session_created", sessionPayload(session));
        if (session.salesmanUserId() == null) {
            // 公共待接入会话需要让所有在线业务员刷新队列；最终接入资格仍由数据库条件更新决定。
            sessionRegistry.broadcast("salesman", payload);
        } else {
            sessionRegistry.send("salesman", session.salesmanUserId(), payload);
        }
    }

    private void notifyUpdated(HumanCustomerSessionVo session) {
        String payload = event("session_updated", sessionPayload(session));
        if (session.salesmanUserId() == null) {
            sessionRegistry.broadcast("salesman", payload);
        } else {
            sessionRegistry.send("salesman", session.salesmanUserId(), payload);
        }
    }

    private void notifyMessage(HumanCustomerSessionVo session,
                               com.ruoyi.agent.model.vo.HumanCustomerMessageVo message) {
        if (message == null) {
            return;
        }
        String payload = event("message", message);
        if ("salesman".equals(message.senderType())) {
            sessionRegistry.send("owner", session.ownerUserId(), payload);
        } else if ("owner".equals(message.senderType()) && session.salesmanUserId() != null) {
            sessionRegistry.send("salesman", session.salesmanUserId(), payload);
        }
    }

    private void notifyStatus(String type, HumanCustomerSessionVo session, Object systemMessage) {
        Map<String, Object> data = sessionPayload(session);
        data.put("content", systemMessage == null ? session.latestContent() : systemMessageContent(systemMessage));
        if (systemMessage != null) {
            data.put("message", systemMessage);
        }
        String payload = event(type, data);
        sessionRegistry.send("owner", session.ownerUserId(), payload);
        if (session.salesmanUserId() != null) {
            sessionRegistry.send("salesman", session.salesmanUserId(), payload);
        }
    }

    private void notifyPoolChanged(HumanCustomerSessionVo session) {
        // 公共会话被接入后，其他业务员只需要重新汇总队列，不应再收到该会话的客户详情。
        sessionRegistry.broadcast("salesman", event("session_pool_changed", Map.of("sessionId", session.id())));
    }

    private Map<String, Object> sessionPayload(HumanCustomerSessionVo session) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", session.id());
        data.put("ownerName", session.ownerName());
        data.put("salesmanUserId", session.salesmanUserId());
        data.put("salesmanName", session.salesmanName());
        data.put("status", session.status());
        data.put("latestContent", session.latestContent());
        data.put("lastMessageAt", session.lastMessageAt());
        data.put("assignedAt", session.assignedAt());
        return data;
    }

    private String systemMessageContent(Object systemMessage) {
        if (systemMessage instanceof com.ruoyi.agent.model.vo.HumanCustomerMessageVo message) {
            return message.content();
        }
        return String.valueOf(systemMessage);
    }

    private String event(String type, Object data) {
        try {
            return objectMapper.writeValueAsString(Map.of("type", type, "data", data));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("人工客服实时状态序列化失败", exception);
        }
    }
}
