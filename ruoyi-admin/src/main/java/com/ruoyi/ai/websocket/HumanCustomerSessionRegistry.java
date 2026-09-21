package com.ruoyi.ai.websocket;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** 当前应用实例内的人工客服实时连接登记表。 */
@Slf4j
@Service
public class HumanCustomerSessionRegistry {

    private final Map<String, Map<String, WebSocketSession>> sessions = new ConcurrentHashMap<>();
    private final Map<String, ConnectionActivity> activities = new ConcurrentHashMap<>();

    @Value("${customer-service.websocket-idle-timeout-seconds:1800}")
    private long idleTimeoutSeconds = 1800;
    @Value("${customer-service.websocket-heartbeat-interval-ms:30000}")
    private long heartbeatIntervalMs = 30000;
    /**
     * Spring DevTools 重启会先销毁旧容器、再异步触发底层连接关闭回调。
     * 停止标记用于阻断这段窗口内的新登记和消息发送，避免旧会话再次进入关闭流程。
     */
    private final AtomicBoolean stopping = new AtomicBoolean(false);

    public void register(String participantType, Long userId, WebSocketSession session) {
        if (stopping.get()) {
            closeQuietly(session);
            return;
        }
        String key = key(participantType, userId);
        WebSocketSession decorated = new ConcurrentWebSocketSessionDecorator(session, 10000, 128 * 1024);
        sessions.computeIfAbsent(key, ignored -> new ConcurrentHashMap<>()).put(session.getId(), decorated);
        activities.put(session.getId(), new ConnectionActivity(key, decorated, System.currentTimeMillis()));
    }

    public void unregister(String participantType, Long userId, String sessionId) {
        String key = key(participantType, userId);
        activities.remove(sessionId);
        Map<String, WebSocketSession> userSessions = sessions.get(key);
        if (userSessions == null) {
            return;
        }
        userSessions.remove(sessionId);
        if (userSessions.isEmpty()) {
            sessions.remove(key, userSessions);
        }
    }

    /** 一名用户可能在 App 和小程序同时在线，因此向其全部活动端广播。 */
    public void send(String participantType, Long userId, String payload) {
        if (stopping.get()) {
            return;
        }
        Map<String, WebSocketSession> userSessions = sessions.get(key(participantType, userId));
        if (userSessions == null) {
            return;
        }
        userSessions.values().forEach(session -> {
            try {
                if (session.isOpen()) {
                    sendSafely(session, payload);
                    markBusinessActivity(session);
                } else {
                    unregister(participantType, userId, session.getId());
                }
            } catch (IOException exception) {
                log.trace("人工客服连接已断开，停止发送，sessionId={}", session.getId());
                unregister(participantType, userId, session.getId());
            } catch (RuntimeException exception) {
                log.trace("人工客服实时连接不可用，停止发送，sessionId={}", session.getId());
                unregister(participantType, userId, session.getId());
            }
        });
    }

    /** 向当前实例内指定身份的所有在线账号广播队列变化，公共待接入会话的抢占仍由数据库保证。 */
    public void broadcast(String participantType, String payload) {
        if (stopping.get()) {
            return;
        }
        String prefix = participantType + ':';
        sessions.forEach((key, userSessions) -> {
            if (!key.startsWith(prefix)) {
                return;
            }
            userSessions.values().forEach(session -> {
                try {
                    if (session.isOpen()) {
                        sendSafely(session, payload);
                        markBusinessActivity(session);
                    } else {
                        removeSession(key, userSessions, session.getId());
                    }
                } catch (IOException exception) {
                    log.trace("人工客服广播连接已断开，sessionId={}", session.getId());
                    removeSession(key, userSessions, session.getId());
                } catch (RuntimeException exception) {
                    log.trace("人工客服广播连接不可用，sessionId={}", session.getId());
                    removeSession(key, userSessions, session.getId());
                }
            });
        });
    }

    /** 心跳只证明传输连接仍在，不刷新业务活动时间，也不参与未读和消息游标。 */
    @Scheduled(fixedDelayString = "${customer-service.websocket-heartbeat-interval-ms:30000}")
    public void sendHeartbeat() {
        if (stopping.get() || heartbeatIntervalMs <= 0) return;
        String payload = "{\"type\":\"heartbeat\",\"data\":{\"timestamp\":"
            + System.currentTimeMillis() + "}}";
        sessions.forEach((key, userSessions) -> userSessions.values().forEach(session -> {
            try {
                if (session.isOpen()) {
                    sendSafely(session, payload);
                } else {
                    removeSession(key, userSessions, session.getId());
                }
            } catch (IOException | RuntimeException exception) {
                log.trace("人工客服心跳发送失败，sessionId={}", session.getId());
                removeSession(key, userSessions, session.getId());
            }
        }));
    }

    @PreDestroy
    public void closeAll() {
        if (!stopping.compareAndSet(false, true)) {
            return;
        }
        // 必须先清空登记表：关闭底层 Tomcat 会话时可能同步触发传输异常回调，
        // 该回调不能再从旧表中取到会话并发起第二次关闭。
        List<WebSocketSession> snapshot = new ArrayList<>();
        sessions.values().forEach(group -> snapshot.addAll(group.values()));
        sessions.clear();
        activities.clear();
        snapshot.forEach(this::closeQuietly);
    }

    /**
     * 仅按业务活动计时，心跳和连接本身不会刷新时间。超时只释放传输连接，绝不修改人工会话状态。
     */
    @Scheduled(fixedDelayString = "${customer-service.websocket-idle-check-interval-ms:60000}")
    public void closeIdleConnections() {
        if (stopping.get() || idleTimeoutSeconds <= 0) return;
        long threshold = System.currentTimeMillis() - idleTimeoutSeconds * 1000L;
        activities.forEach((sessionId, activity) -> {
            if (activity.lastBusinessActivityAt() >= threshold || !activity.session().isOpen()) return;
            try {
                if (activity.session().isOpen()) {
                    activity.session().sendMessage(new TextMessage(
                        "{\"type\":\"transport_idle_closed\",\"data\":{\"reason\":\"idle_timeout\"}}"));
                    activity.session().close(new CloseStatus(4001, "idle_timeout"));
                }
            } catch (IOException exception) {
                log.debug("关闭人工客服空闲连接失败，sessionId={}", sessionId, exception);
            } finally {
                activities.remove(sessionId, activity);
            }
        });
    }

    /** WebSocket 收到业务消息时刷新业务活动时间。 */
    public void markBusinessActivity(WebSocketSession session) {
        if (session == null) return;
        activities.computeIfPresent(session.getId(), (ignored, activity) ->
            new ConnectionActivity(activity.key(), activity.session(), System.currentTimeMillis()));
    }

    public boolean isStopping() {
        return stopping.get();
    }

    private void closeQuietly(WebSocketSession session) {
        try {
            if (session.isOpen()) {
                session.close(CloseStatus.GOING_AWAY);
            }
        } catch (IOException | RuntimeException ignored) {
            // 容器停止时底层通道可能已被 Tomcat 释放，继续关闭只会制造无意义的异常日志。
        }
    }

    private void sendSafely(WebSocketSession session, String payload) throws IOException {
        if (session.isOpen()) {
            session.sendMessage(new TextMessage(payload));
        }
    }

    private void removeSession(String key, Map<String, WebSocketSession> userSessions, String sessionId) {
        userSessions.remove(sessionId);
        activities.remove(sessionId);
        if (userSessions.isEmpty()) {
            sessions.remove(key, userSessions);
        }
    }

    private record ConnectionActivity(String key, WebSocketSession session, long lastBusinessActivityAt) {
    }

    private String key(String participantType, Long userId) {
        return participantType + ':' + userId;
    }
}
