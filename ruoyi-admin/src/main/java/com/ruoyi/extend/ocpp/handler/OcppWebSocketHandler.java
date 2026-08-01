package com.ruoyi.extend.ocpp.handler;

import com.ruoyi.extend.config.OcppProperties;
import com.ruoyi.extend.ocpp.service.OcppMessageService;
import com.ruoyi.extend.ocpp.support.OcppChargePointId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * OCPP 1.6J WebSocket 接入端点。
 *
 * <p>OCPP 1.6J 仅使用文本 JSON 帧。处理器只负责连接生命周期和协议响应发送，
 * 业务落库统一委托给 {@link OcppMessageService}，保持网络层与充电业务解耦。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OcppWebSocketHandler extends TextWebSocketHandler {

    private static final String CHARGE_POINT_ID_ATTRIBUTE = "ocppChargePointId";

    private final OcppProperties properties;
    private final OcppMessageService messageService;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        String chargePointId = resolveChargePointId(session.getUri());
        if (chargePointId == null) {
            session.close(CloseStatus.BAD_DATA.withReason("OCPP 地址必须包含 chargePointId"));
            return;
        }
        WebSocketSession decoratedSession = new ConcurrentWebSocketSessionDecorator(
            session, 10000, properties.getMessageSizeLimitBytes() * 2);
        if (!messageService.registerSession(chargePointId, decoratedSession)) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("未登记的 OCPP 设备"));
            return;
        }
        session.getAttributes().put(CHARGE_POINT_ID_ATTRIBUTE, chargePointId);
        log.info("OCPP 设备已连接，chargePointId={}, sessionId={}", chargePointId, session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        if (message.getPayloadLength() > properties.getMessageSizeLimitBytes()) {
            session.close(CloseStatus.TOO_BIG_TO_PROCESS.withReason("OCPP 报文超过大小限制"));
            return;
        }
        String chargePointId = (String) session.getAttributes().get(CHARGE_POINT_ID_ATTRIBUTE);
        if (chargePointId == null) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("OCPP 设备尚未完成登记"));
            return;
        }
        if (!messageService.isCurrentSession(chargePointId, session.getId())) {
            // 新连接已替换当前会话时，旧连接不能继续写入设备状态或订单快照。
            session.close(CloseStatus.NORMAL.withReason("OCPP 设备会话已被新连接替换"));
            return;
        }
        String response = messageService.handleMessage(chargePointId, message.getPayload());
        if (response != null && !messageService.sendResponse(chargePointId, session.getId(), response)) {
            // 处理期间发生重连时丢弃旧会话响应，避免把旧请求的 uniqueId 回给新连接。
            session.close(CloseStatus.NORMAL.withReason("OCPP 设备会话已被新连接替换"));
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        try {
            session.close(CloseStatus.BAD_DATA.withReason("OCPP 1.6J 仅支持文本 JSON 报文"));
        } catch (IOException e) {
            // 关闭连接时的 IO 异常无需向上抛出，父类签名不允许声明 checked 异常。
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String chargePointId = (String) session.getAttributes().get(CHARGE_POINT_ID_ATTRIBUTE);
        if (chargePointId != null) {
            messageService.unregisterSession(chargePointId, session.getId());
            log.info("OCPP 设备已断开，chargePointId={}, status={}", chargePointId, status);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws IOException {
        log.warn("OCPP WebSocket 传输异常，sessionId={}", session.getId(), exception);
        if (session.isOpen()) {
            session.close(CloseStatus.SERVER_ERROR);
        }
    }

    private String resolveChargePointId(URI uri) {
        if (uri == null || uri.getPath() == null) {
            return null;
        }
        int separator = uri.getPath().lastIndexOf('/');
        if (separator < 0 || separator == uri.getPath().length() - 1) {
            return null;
        }
        String encoded = uri.getPath().substring(separator + 1);
        String chargePointId = UriUtils.decode(encoded, StandardCharsets.UTF_8);
        return OcppChargePointId.isValid(chargePointId) ? chargePointId : null;
    }
}
