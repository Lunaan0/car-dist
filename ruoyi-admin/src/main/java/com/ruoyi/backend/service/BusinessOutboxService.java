package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.mapper.BusinessOutboxMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 业务事件 Outbox 的幂等写入与发布状态维护。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BusinessOutboxService extends ServiceImpl<BusinessOutboxMapper, BusinessOutbox> {

    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_PUBLISHED = "published";
    public static final String STATUS_DEAD_LETTER = "dead_letter";
    private static final long CLAIM_LEASE_SECONDS = 300L;
    private static final int MAX_RETRY_COUNT = 8;
    private static final String DEAD_LETTER_ALERT_AGGREGATE_TYPE = "system_exception";

    private final ObjectMapper objectMapper;

    /**
     * 由调用方业务事务直接调用；同一 idempotencyKey 重复到达只返回已有事件。
     */
    public BusinessOutbox append(String aggregateType,
                                 Long aggregateId,
                                 String eventType,
                                 String idempotencyKey,
                                 Map<String, Object> payload) {
        if (aggregateType == null || aggregateType.isBlank()
            || eventType == null || eventType.isBlank()
            || idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ServiceException("业务事件缺少聚合类型、事件类型或幂等键");
        }
        BusinessOutbox existing = findByIdempotencyKey(idempotencyKey);
        if (existing != null) {
            return existing;
        }
        for (int attempt = 0; attempt < 3; attempt++) {
            BusinessOutbox event = new BusinessOutbox();
            event.setEventId(UUID.randomUUID().toString());
            event.setAggregateType(aggregateType);
            event.setAggregateId(aggregateId);
            event.setAggregateSequence(nextSequence(aggregateType, aggregateId));
            event.setEventType(eventType);
            event.setIdempotencyKey(idempotencyKey);
            event.setPayloadJson(writePayload(payload));
            event.setPublishStatus(STATUS_PENDING);
            event.setRetryCount(0);
            event.setCreateTime(LocalDateTime.now());
            try {
                save(event);
                return event;
            } catch (DuplicateKeyException duplicate) {
                BusinessOutbox concurrent = findByIdempotencyKey(idempotencyKey);
                if (concurrent != null) {
                    return concurrent;
                }
                // 同一聚合并发写了别的事件导致 sequence 冲突，重新读取序号再试。
            }
        }
        throw new ServiceException("业务事件写入失败，请稍后重试");
    }

    public List<BusinessOutbox> listPending(int limit) {
        return list(new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getPublishStatus, STATUS_PENDING)
            .and(wrapper -> wrapper.isNull(BusinessOutbox::getNextRetryTime)
                .or().le(BusinessOutbox::getNextRetryTime, LocalDateTime.now()))
            // 前序事件处于退避或失败状态时，后序事件也必须等待，禁止跨过 aggregateSequence。
            .notExists("SELECT 1 FROM business_outbox previous_event "
                + "WHERE previous_event.aggregate_type = business_outbox.aggregate_type "
                + "AND previous_event.aggregate_id = business_outbox.aggregate_id "
                + "AND previous_event.aggregate_sequence < business_outbox.aggregate_sequence "
                + "AND previous_event.publish_status <> 'published'")
            .orderByAsc(BusinessOutbox::getAggregateType)
            .orderByAsc(BusinessOutbox::getAggregateId)
            .orderByAsc(BusinessOutbox::getAggregateSequence)
            .last("LIMIT " + Math.max(1, Math.min(limit, 500))));
    }

    /**
     * 原子认领一个待发布事件。
     *
     * <p>定时任务可能同时运行在多个应用实例中，单纯先查再处理会让多个实例同时执行同一事件的外部副作用。
     * 这里复用 {@code next_retry_time} 作为消费租约：只有成功把到期时间推进的实例可以处理；实例异常退出后，
     * 租约到期会重新进入待处理集合，不会形成永久卡死事件。</p>
     */
    public boolean tryClaim(Long id) {
        LocalDateTime now = LocalDateTime.now();
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getPublishStatus, STATUS_PENDING)
            .and(wrapper -> wrapper.isNull(BusinessOutbox::getNextRetryTime)
                .or().le(BusinessOutbox::getNextRetryTime, now))
            .set(BusinessOutbox::getNextRetryTime, now.plusSeconds(CLAIM_LEASE_SECONDS)));
    }

    public boolean markPublished(Long id) {
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getPublishStatus, STATUS_PENDING)
            .set(BusinessOutbox::getPublishStatus, STATUS_PUBLISHED)
            .set(BusinessOutbox::getPublishedTime, LocalDateTime.now())
            .set(BusinessOutbox::getLastError, null));
    }

    public void markRetry(Long id, String error) {
        BusinessOutbox event = getById(id);
        if (event == null || !STATUS_PENDING.equals(event.getPublishStatus())) {
            return;
        }
        int retry = event.getRetryCount() == null ? 1 : event.getRetryCount() + 1;
        if (retry >= MAX_RETRY_COUNT) {
            // 死信不再无限占用消费线程。事件保留错误和顺序信息，等待人工核对业务事实后重试，
            // 不允许消费者静默跳过或直接丢弃。
            boolean movedToDeadLetter = update(new LambdaUpdateWrapper<BusinessOutbox>()
                .eq(BusinessOutbox::getId, id)
                .eq(BusinessOutbox::getPublishStatus, STATUS_PENDING)
                .set(BusinessOutbox::getPublishStatus, STATUS_DEAD_LETTER)
                .set(BusinessOutbox::getRetryCount, retry)
                .set(BusinessOutbox::getNextRetryTime, null)
                .set(BusinessOutbox::getLastError, abbreviate(error, 1000)));
            if (movedToDeadLetter) {
                appendDeadLetterAlert(event, error);
            }
            return;
        }
        update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getPublishStatus, STATUS_PENDING)
            .set(BusinessOutbox::getRetryCount, retry)
            .set(BusinessOutbox::getNextRetryTime, LocalDateTime.now().plusSeconds(Math.min(300, retry * 15L)))
            .set(BusinessOutbox::getLastError, abbreviate(error, 1000)));
    }

    /**
     * 仅允许人工将死信事件重新放回待发布队列。保留原始幂等键和聚合序号，
     * 因此人工重试不会创建第二条业务事件，也不会破坏同一聚合的处理顺序。
     */
    public boolean retryDeadLetter(Long id) {
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getPublishStatus, STATUS_DEAD_LETTER)
            .set(BusinessOutbox::getPublishStatus, STATUS_PENDING)
            .set(BusinessOutbox::getRetryCount, 0)
            .set(BusinessOutbox::getNextRetryTime, LocalDateTime.now())
            .set(BusinessOutbox::getLastError, null));
    }

    /**
     * 返回已经停止自动消费的死信事件。这里只暴露事件事实、重试次数与最后错误，
     * 不在查询时改变状态，避免管理端浏览行为意外触发业务消息重复投递。
     */
    public IPage<BusinessOutbox> pageDeadLetters(Integer pageNum, Integer pageSize) {
        int current = Math.max(1, pageNum == null ? 1 : pageNum);
        int size = Math.max(1, Math.min(100, pageSize == null ? 20 : pageSize));
        return page(new Page<>(current, size), new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getPublishStatus, STATUS_DEAD_LETTER)
            .orderByAsc(BusinessOutbox::getCreateTime)
            .orderByAsc(BusinessOutbox::getId));
    }

    private long nextSequence(String aggregateType, Long aggregateId) {
        BusinessOutbox last = getOne(new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getAggregateType, aggregateType)
            .eq(BusinessOutbox::getAggregateId, aggregateId)
            .orderByDesc(BusinessOutbox::getAggregateSequence)
            .last("LIMIT 1"), false);
        return last == null || last.getAggregateSequence() == null ? 1L : last.getAggregateSequence() + 1L;
    }

    private BusinessOutbox findByIdempotencyKey(String idempotencyKey) {
        return getOne(new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getIdempotencyKey, idempotencyKey)
            .last("LIMIT 1"), false);
    }

    private String writePayload(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload == null ? Map.of() : payload);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("业务事件正文序列化失败");
        }
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    /**
     * Dead-letter alerts use a separate aggregate so a failed business event cannot block its own alert.
     * The reserved aggregate type also prevents an alert failure from recursively creating more alerts.
     */
    private void appendDeadLetterAlert(BusinessOutbox event, String error) {
        if (DEAD_LETTER_ALERT_AGGREGATE_TYPE.equals(event.getAggregateType())) {
            return;
        }
        try {
            String eventKey = event.getEventId() == null
                ? String.valueOf(event.getId()) : event.getEventId();
            Map<String, Object> templateParams = new LinkedHashMap<>();
            templateParams.put("taskName", event.getEventType() == null ? "未知任务" : event.getEventType());
            templateParams.put("failureReason", abbreviate(error == null ? "未知错误" : error, 500));
            templateParams.put("businessNo", eventKey);
            templateParams.put("aggregateType", event.getAggregateType());
            if (event.getAggregateId() != null) {
                templateParams.put("aggregateId", event.getAggregateId());
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sceneCode", "exception");
            payload.put("outId", "outbox-dead-letter:" + eventKey);
            payload.put("templateParams", templateParams);
            append(DEAD_LETTER_ALERT_AGGREGATE_TYPE, event.getId(),
                DistMessageNotifyService.EVENT_BACKEND_SCENE_PUBLISH,
                "system-exception:outbox-dead-letter:" + eventKey, payload);
        } catch (Exception alertException) {
            // The original dead letter remains queryable even when the secondary alert cannot be queued.
            log.error("死信告警事件入队失败，原事件 eventId={}", event.getEventId(), alertException);
        }
    }
}
