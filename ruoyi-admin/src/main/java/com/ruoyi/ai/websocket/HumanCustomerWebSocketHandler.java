package com.ruoyi.ai.websocket;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.ai.entity.vo.HumanCustomerMessageVO;
import com.ruoyi.ai.service.IHumanCustomerService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.nio.channels.ClosedChannelException;
import java.net.SocketException;
import java.util.LinkedHashMap;
import java.util.Map;

/** 人工客服文本消息 WebSocket 处理器。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HumanCustomerWebSocketHandler extends TextWebSocketHandler {

    private final IHumanCustomerService humanCustomerService;
    private final HumanCustomerSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        IHumanCustomerService.WsPrincipal principal = principal(session);
        if (principal == null) {
            closeQuietly(session, CloseStatus.POLICY_VIOLATION.withReason("人工客服连接身份无效"));
            return;
        }
        sessionRegistry.register(principal.participantType(), principal.userId(), session);
        sendToConnection(session, event("connected", Map.of("participantType", principal.participantType())));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        IHumanCustomerService.WsPrincipal principal = principal(session);
        if (principal == null) {
            closeQuietly(session, CloseStatus.POLICY_VIOLATION.withReason("人工客服连接身份无效"));
            return;
        }
        try {
            Map<String, Object> payload = objectMapper.readValue(message.getPayload(), new TypeReference<>() { });
            if (!"message".equals(String.valueOf(payload.get("type")))) {
                sendToConnection(session, event("error", Map.of("message", "不支持的人工客服消息类型")));
                return;
            }
            String sessionId = text(payload.get("sessionId"));
            String content = text(payload.get("content"));
            String clientMessageId = text(payload.get("clientMessageId"));
            HumanCustomerMessageVO saved = "owner".equals(principal.participantType())
                ? humanCustomerService.sendOwnerMessage(principal.userId(), sessionId, content, clientMessageId)
                : humanCustomerService.sendSalesmanMessage(principal.userId(), sessionId, content, clientMessageId);
            // 只有真实人工消息成功落库才属于业务活动；非法帧和校验失败不能无限延长连接生命周期。
            sessionRegistry.markBusinessActivity(session);
            sendToConnection(session, event("message_ack", saved));
        } catch (Exception exception) {
            log.debug("处理人工客服 WebSocket 消息失败，sessionId={}", session.getId(), exception);
            sendToConnection(session, event("error", Map.of("message", safeMessage(exception))));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        IHumanCustomerService.WsPrincipal principal = principal(session);
        if (principal != null) {
            sessionRegistry.unregister(principal.participantType(), principal.userId(), session.getId());
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        IHumanCustomerService.WsPrincipal principal = principal(session);
        if (principal != null) {
            sessionRegistry.unregister(principal.participantType(), principal.userId(), session.getId());
        }
        if (sessionRegistry.isStopping() || hasClosedChannelCause(exception) || isClientDisconnect(exception)) {
            // DevTools 重启和客户端先断开时，Tomcat 仍可能回调已关闭通道；此时不能再次 close。
            log.trace("人工客服 WebSocket 已关闭，忽略传输回调，sessionId={}", session.getId());
            return;
        }
        log.debug("人工客服 WebSocket 传输异常，sessionId={}", session.getId(), exception);
        closeQuietly(session, CloseStatus.SERVER_ERROR);
    }

    private IHumanCustomerService.WsPrincipal principal(WebSocketSession session) {
        Object userId = session.getAttributes().get(HumanCustomerHandshakeInterceptor.USER_ID_ATTRIBUTE);
        Object participantType = session.getAttributes().get(HumanCustomerHandshakeInterceptor.PARTICIPANT_TYPE_ATTRIBUTE);
        return userId instanceof Long && participantType instanceof String
            ? new IHumanCustomerService.WsPrincipal((Long) userId, (String) participantType) : null;
    }

    private String event(String type, Object data) {
        try {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("type", type);
            result.put("data", data);
            return objectMapper.writeValueAsString(result);
        } catch (Exception exception) {
            throw new IllegalStateException("人工客服实时消息序列化失败", exception);
        }
    }

    private void sendToConnection(WebSocketSession session, String payload) {
        try {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(payload));
            }
        } catch (IOException | RuntimeException exception) {
            // 客户端可能刚好退出页面；发送失败立即移除登记，后续传输回调再次清理也是幂等的。
            log.trace("人工客服响应发送失败，sessionId={}", session.getId());
            IHumanCustomerService.WsPrincipal principal = principal(session);
            if (principal != null) {
                sessionRegistry.unregister(principal.participantType(), principal.userId(), session.getId());
            }
        }
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String safeMessage(Exception exception) {
        if (exception instanceof ServiceException && exception.getMessage() != null && !exception.getMessage().isBlank()) {
            return exception.getMessage();
        }
        // WebSocket 可能收到数据库或 JSON 序列化异常，不能把内部实现、SQL 和堆栈信息回传给客户端。
        return "消息发送失败，请稍后重试";
    }

    private boolean hasClosedChannelCause(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof ClosedChannelException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private boolean isClientDisconnect(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof SocketException) {
                return true;
            }
            String className = current.getClass().getName();
            String message = current.getMessage();
            if (className.contains("ClientAbortException") || className.contains("BrokenPipe")
                || (message != null && (message.contains("Connection reset") || message.contains("Broken pipe")))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void closeQuietly(WebSocketSession session, CloseStatus status) {
        try {
            if (session.isOpen()) {
                session.close(status);
            }
        } catch (IOException | RuntimeException ignored) {
            // 关闭异常不再向客户端回写，避免传输故障进入递归错误处理。
        }
    }
}
