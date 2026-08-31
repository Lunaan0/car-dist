package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * RabbitMQ 上传输的稳定业务事件契约。
 *
 * <p>消费者只能依赖该契约，不得直接依赖 Outbox 表实体；这样调整 Outbox 的重试、租约字段时不会破坏消息兼容性。
 * 为平滑迁移既有业务服务，保留生成只读 Outbox 兼容快照的方法，快照不能再用于修改投递状态。</p>
 */
@Data
public class BusinessEventEnvelope {
    private String eventId;
    private String aggregateType;
    private Long aggregateId;
    private Long aggregateSequence;
    private String eventType;
    private String schemaVersion;
    private LocalDateTime occurredAt;
    private String traceId;
    private String idempotencyKey;
    private JsonNode payload;

    /** Jackson 反序列化后立即复制正文，避免调用方持有并修改消息树。 */
    public void setPayload(JsonNode payload) {
        this.payload = payload == null ? null : payload.deepCopy();
    }

    /** 消费者拿到独立副本，不能通过 payload 引用修改原始事件正文。 */
    public JsonNode getPayload() {
        return payload == null ? null : payload.deepCopy();
    }

    public static BusinessEventEnvelope fromOutbox(BusinessOutbox outbox, ObjectMapper objectMapper) {
        try {
            BusinessEventEnvelope event = new BusinessEventEnvelope();
            event.setEventId(outbox.getEventId());
            event.setAggregateType(outbox.getAggregateType());
            event.setAggregateId(outbox.getAggregateId());
            event.setAggregateSequence(outbox.getAggregateSequence());
            event.setEventType(outbox.getEventType());
            event.setSchemaVersion("v1");
            event.setOccurredAt(outbox.getCreateTime());
            event.setIdempotencyKey(outbox.getIdempotencyKey());
            event.setPayload(objectMapper.readTree(outbox.getPayloadJson() == null ? "{}" : outbox.getPayloadJson()));
            event.setTraceId(event.getPayload().path("traceId").asText(null));
            return event;
        } catch (Exception exception) {
            throw new IllegalArgumentException("业务 Outbox 事件正文无法转换为 RabbitMQ 事件", exception);
        }
    }

    public BusinessOutbox toOutboxSnapshot(ObjectMapper objectMapper) {
        try {
            BusinessOutbox outbox = new BusinessOutbox();
            outbox.setEventId(eventId);
            outbox.setAggregateType(aggregateType);
            outbox.setAggregateId(aggregateId);
            outbox.setAggregateSequence(aggregateSequence);
            outbox.setEventType(eventType);
            outbox.setIdempotencyKey(idempotencyKey);
            outbox.setPayloadJson(objectMapper.writeValueAsString(payload == null ? objectMapper.createObjectNode() : payload));
            outbox.setCreateTime(occurredAt);
            return outbox;
        } catch (Exception exception) {
            throw new IllegalArgumentException("RabbitMQ 事件正文无法转换为兼容快照", exception);
        }
    }
}
