package com.ruoyi.extend.ocpp.model;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ruoyi.extend.ocpp.exceptions.OcppProtocolException;
import com.ruoyi.extend.ocpp.model.OcppCall;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * OCPP 1.6J 数组帧的最小编解码器。
 *
 * <p>业务服务只接收已经验证为 CALL 的结构化报文，避免各业务分支重复处理
 * 数组长度、消息类型和 payload 类型等协议细节。</p>
 */
@Component
@RequiredArgsConstructor
public class OcppMessageCodec {

    private static final int CALL = 2;
    private static final int CALL_RESULT = 3;
    private static final int CALL_ERROR = 4;

    private final ObjectMapper objectMapper;

    /**
     * 读取帧类型，但不把非 CALL 帧误交给业务 Action 处理。
     */
    public int parseMessageType(String rawMessage) {
        JsonNode root = parseFrame(rawMessage);
        if (!root.isArray() || root.isEmpty() || !root.path(0).canConvertToInt()) {
            throw new OcppProtocolException("FormationViolation", "OCPP 报文结构不正确");
        }
        int messageType = root.path(0).asInt(-1);
        if (messageType != CALL && messageType != CALL_RESULT && messageType != CALL_ERROR) {
            throw new OcppProtocolException("FormationViolation", "OCPP 报文类型不支持");
        }
        return messageType;
    }

    public OcppCall parseCall(String rawMessage) {
        JsonNode root = parseFrame(rawMessage);
        if (!root.isArray() || root.size() != 4 || root.path(0).asInt(-1) != CALL) {
            throw new OcppProtocolException("FormationViolation", "OCPP CALL 报文结构不正确");
        }
        if (!root.path(1).isTextual() || !root.path(2).isTextual() || !root.path(3).isObject()) {
            throw new OcppProtocolException("FormationViolation", "OCPP CALL 报文缺少唯一标识、动作或对象载荷");
        }
        return new OcppCall(root.get(1).asText(), root.get(2).asText(), root.get(3));
    }

    public OcppCallResult parseCallResult(String rawMessage) {
        JsonNode root = parseFrame(rawMessage);
        if (!root.isArray() || root.size() != 3 || root.path(0).asInt(-1) != CALL_RESULT
            || !root.path(1).isTextual() || !root.path(2).isObject()) {
            throw new OcppProtocolException("FormationViolation", "OCPP CALLRESULT 报文结构不正确");
        }
        return new OcppCallResult(root.get(1).asText(), root.get(2));
    }

    public OcppCallError parseCallError(String rawMessage) {
        JsonNode root = parseFrame(rawMessage);
        if (!root.isArray() || root.size() != 5 || root.path(0).asInt(-1) != CALL_ERROR
            || !root.path(1).isTextual() || !root.path(2).isTextual() || !root.path(3).isTextual()
            || !root.path(4).isObject()) {
            throw new OcppProtocolException("FormationViolation", "OCPP CALLERROR 报文结构不正确");
        }
        return new OcppCallError(root.get(1).asText(), root.get(2).asText(), root.get(3).asText(), root.get(4));
    }

    public String callResult(String uniqueId, ObjectNode payload) {
        ArrayNode frame = objectMapper.createArrayNode();
        frame.add(CALL_RESULT);
        frame.add(uniqueId);
        frame.add(payload);
        return write(frame);
    }

    public String callError(String uniqueId, String errorCode, String description) {
        ArrayNode frame = objectMapper.createArrayNode();
        frame.add(CALL_ERROR);
        frame.add(uniqueId == null ? "" : uniqueId);
        frame.add(errorCode);
        frame.add(description);
        frame.addObject();
        return write(frame);
    }

    public String call(String uniqueId, String action, ObjectNode payload) {
        ArrayNode frame = objectMapper.createArrayNode();
        frame.add(CALL);
        frame.add(uniqueId);
        frame.add(action);
        frame.add(payload);
        return write(frame);
    }

    public ObjectNode objectNode() {
        return objectMapper.createObjectNode();
    }

    private String write(JsonNode frame) {
        try {
            return objectMapper.writeValueAsString(frame);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("序列化 OCPP 报文失败", exception);
        }
    }

    private JsonNode parseFrame(String rawMessage) {
        try {
            return objectMapper.readTree(rawMessage);
        } catch (JsonProcessingException exception) {
            throw new OcppProtocolException("FormationViolation", "OCPP 报文不是合法 JSON");
        }
    }
}
