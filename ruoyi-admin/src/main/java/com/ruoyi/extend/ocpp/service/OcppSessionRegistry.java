package com.ruoyi.extend.ocpp.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 当前应用实例内的充电桩在线会话。
 *
 * <p>同一 chargePointId 只允许保留最新连接。桩端网络切换或重连后，新会话替换旧会话，
 * 防止远程命令被发送到已经失效的连接。该实现不跨实例共享，因此一期部署要求单实例。</p>
 */
@Slf4j
@Service
public class OcppSessionRegistry {

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    public void register(String chargePointId, WebSocketSession session) {
        WebSocketSession previous = sessions.put(chargePointId, session);
        if (previous != null && !previous.getId().equals(session.getId())) {
            closeQuietly(previous, CloseStatus.NORMAL.withReason("设备已建立新连接"));
        }
    }

    public Optional<WebSocketSession> get(String chargePointId) {
        WebSocketSession session = sessions.get(chargePointId);
        return session != null && session.isOpen() ? Optional.of(session) : Optional.empty();
    }

    public boolean isCurrent(String chargePointId, String sessionId) {
        WebSocketSession current = sessions.get(chargePointId);
        return current != null && current.isOpen() && current.getId().equals(sessionId);
    }

    public boolean unregister(String chargePointId, String sessionId) {
        WebSocketSession current = sessions.get(chargePointId);
        if (current == null || !current.getId().equals(sessionId)) {
            return false;
        }
        return sessions.remove(chargePointId, current);
    }

    public void send(String chargePointId, String payload) {
        WebSocketSession session = get(chargePointId)
            .orElseThrow(() -> new IllegalStateException("充电桩当前不在线，无法下发指令"));
        send(chargePointId, session, payload);
    }

    /**
     * 仅向产生当前请求的会话回包。设备重连替换会话后，旧会话迟到的处理结果不得发送到新连接。
     */
    public boolean sendIfCurrent(String chargePointId, String expectedSessionId, String payload) {
        WebSocketSession session = sessions.get(chargePointId);
        if (session == null || !session.isOpen() || !session.getId().equals(expectedSessionId)) {
            return false;
        }
        send(chargePointId, session, payload);
        return true;
    }

    private void send(String chargePointId, WebSocketSession session, String payload) {
        try {
            session.sendMessage(new TextMessage(payload));
        } catch (IOException exception) {
            unregister(chargePointId, session.getId());
            throw new IllegalStateException("向充电桩发送 OCPP 指令失败", exception);
        }
    }

    @PreDestroy
    public void closeAll() {
        sessions.values().forEach(session -> closeQuietly(session, CloseStatus.GOING_AWAY));
        sessions.clear();
    }

    private void closeQuietly(WebSocketSession session, CloseStatus status) {
        try {
            if (session.isOpen()) {
                session.close(status);
            }
        } catch (IOException exception) {
            log.debug("关闭 OCPP 会话失败，sessionId={}", session.getId(), exception);
        }
    }
}
