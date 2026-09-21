package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.service.DistMessageNotifyService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.enums.PaymentBizType;
import com.ruoyi.server.mapper.BusinessOutboxMapper;
import com.ruoyi.server.mq.BusinessEventTypes;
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
public class BusinessOutboxServiceImpl extends ServiceImpl<BusinessOutboxMapper, BusinessOutbox> implements IBusinessOutboxService {

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_PUBLISHED = "published";
    public static final String STATUS_DEAD_LETTER = "dead_letter";
    public static final String STATUS_SUCCEEDED = "succeeded";
    /** 人工重试已持久化，等待 Retry Dispatcher 收到 Publisher Confirm。 */
    public static final String STATUS_RETRY_REQUESTED = "retry_requested";
    private static final long CLAIM_LEASE_SECONDS = 300L;
    private static final int MAX_RETRY_COUNT = 8;
    private static final String DEAD_LETTER_ALERT_AGGREGATE_TYPE = "system_exception";

    private final ObjectMapper objectMapper;

    /** 由配置覆盖默认租约；字段保持可选以兼容离线单测和历史工具构造。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.ruoyi.server.mq.DistMqProperties mqProperties;

    /**
     * 写入统一支付完成事实。支付交易号作为幂等键的一部分，避免同一业务重新支付或回调重放
     * 把两笔独立交易错误折叠成同一事件。
     */
    public BusinessOutbox appendPaymentCompleted(PaymentBizType bizType, Long bizId, Long transactionId,
                                                  String tradeNo, Long amountCents, LocalDateTime occurredAt) {
        if (bizType == null || bizId == null || amountCents == null || occurredAt == null) {
            throw new ServiceException("支付完成事件缺少业务类型、业务编号、金额或发生时间");
        }
        String transactionKey = transactionId == null ? (tradeNo == null ? occurredAt.toString() : tradeNo)
            : String.valueOf(transactionId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("bizType", bizType.getCode());
        payload.put("bizId", bizId);
        payload.put("transactionId", transactionId);
        payload.put("tradeNo", tradeNo);
        payload.put("amountCents", amountCents);
        payload.put("paidTime", occurredAt.toString());
        payload.put("occurredAt", occurredAt.toString());
        return append("payment", bizId, BusinessEventTypes.PAYMENT_COMPLETED,
            "PAYMENT_COMPLETED:" + bizType.getCode() + ":" + bizId + ":" + transactionKey, payload);
    }

    /** 写入统一支付退款事实，正文和幂等键均由退款流水号固定。 */
    public BusinessOutbox appendPaymentRefunded(PaymentBizType bizType, Long bizId, Long transactionId,
                                                String tradeNo, String refundNo, Long amountCents,
                                                LocalDateTime occurredAt, LocalDateTime originalPaidAt) {
        if (bizType == null || bizId == null || amountCents == null || occurredAt == null) {
            throw new ServiceException("支付退款事件缺少业务类型、业务编号、金额或发生时间");
        }
        String refundKey = refundNo == null || refundNo.isBlank() ? String.valueOf(transactionId) : refundNo;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("bizType", bizType.getCode());
        payload.put("bizId", bizId);
        payload.put("transactionId", transactionId);
        payload.put("tradeNo", tradeNo);
        payload.put("refundNo", refundNo);
        payload.put("amountCents", amountCents);
        payload.put("paidTime", originalPaidAt == null ? null : originalPaidAt.toString());
        payload.put("refundedTime", occurredAt.toString());
        payload.put("occurredAt", occurredAt.toString());
        return append("payment", bizId, BusinessEventTypes.PAYMENT_REFUNDED,
            "PAYMENT_REFUNDED:" + bizType.getCode() + ":" + bizId + ":" + refundKey, payload);
    }

    /** 写入通知责任域的个人场景事件，通知正文和业务跳转目标随原始事实冻结。 */
    public BusinessOutbox appendPersonalScenePublish(String aggregateType, Long aggregateId, String sceneCode,
                                                     Long receiverUserId, String outId, String title, String content,
                                                     String businessTargetType, Long businessOrderId) {
        if (aggregateType == null || aggregateId == null || sceneCode == null || receiverUserId == null
            || outId == null || outId.isBlank()) {
            throw new ServiceException("个人通知事件缺少聚合、场景、接收人或业务键");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sceneCode", sceneCode);
        payload.put("receiverUserId", receiverUserId);
        payload.put("outId", outId);
        payload.put("title", title == null ? "" : title);
        payload.put("content", content == null ? "" : content);
        payload.put("businessTargetType", businessTargetType);
        payload.put("businessOrderId", businessOrderId);
        return append(aggregateType, aggregateId, DistMessageNotifyService.EVENT_PERSONAL_SCENE_PUBLISH,
            "personal-scene:" + sceneCode + ":" + receiverUserId + ":" + outId, payload);
    }

    /**
     * 写入基于当前场景模板的个人站内通知事件。
     *
     * <p>与携带冻结 title/content 的历史入口并存：新事件仅保存结构化参数，消费者在投递时读取
     * 当前场景模板并渲染；旧事件继续保留原文，避免升级或模板调整改变已经入队的通知事实。</p>
     */
    public BusinessOutbox appendPersonalSceneTemplatePublish(String aggregateType, Long aggregateId, String sceneCode,
                                                             Long receiverUserId, String outId,
                                                             Map<String, String> templateParams,
                                                             String businessTargetType, Long businessOrderId) {
        if (aggregateType == null || aggregateId == null || sceneCode == null || receiverUserId == null
            || outId == null || outId.isBlank()) {
            throw new ServiceException("个人模板通知事件缺少聚合、场景、接收人或业务键");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sceneCode", sceneCode);
        payload.put("receiverUserId", receiverUserId);
        payload.put("outId", outId);
        // 参数副本在 Outbox 中冻结，重试不会重新读取已发生变化的业务实体。
        payload.put("templateParams", templateParams == null ? Map.of() : new LinkedHashMap<>(templateParams));
        payload.put("businessTargetType", businessTargetType);
        payload.put("businessOrderId", businessOrderId);
        return append(aggregateType, aggregateId, DistMessageNotifyService.EVENT_PERSONAL_SCENE_PUBLISH,
            "personal-scene:" + sceneCode + ":" + receiverUserId + ":" + outId, payload);
    }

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
            // 链路标识随不可变正文冻结；重试和人工重放不会重新生成新的 traceId。
            Map<String, Object> immutablePayload = new LinkedHashMap<>();
            if (payload != null) {
                immutablePayload.putAll(payload);
            }
            immutablePayload.putIfAbsent("traceId", UUID.randomUUID().toString());
            event.setPayloadJson(writePayload(immutablePayload));
            // publish_status 是历史兼容字段。MQ Relay 和旧编排从这里开始各自维护独立状态，
            // 避免灰度期间一方把另一方的完成状态误判为“已处理”。
            event.setPublishStatus(STATUS_PENDING);
            event.setRetryCount(0);
            event.setMqPublishStatus(STATUS_PENDING);
            event.setMqRetryCount(0);
            event.setLegacyConsumeStatus(STATUS_PENDING);
            event.setLegacyRetryCount(0);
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

    public List<BusinessOutbox> listMqPending(int limit, java.util.Set<String> migratedEventTypes) {
        if (migratedEventTypes == null || migratedEventTypes.isEmpty()) {
            return List.of();
        }
        return list(new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_PENDING)
            .in(BusinessOutbox::getEventType, migratedEventTypes)
            .and(wrapper -> wrapper.isNull(BusinessOutbox::getMqNextRetryTime)
                .or().le(BusinessOutbox::getMqNextRetryTime, LocalDateTime.now()))
            // 前序事件处于退避或失败状态时，后序事件也必须等待，禁止跨过 aggregateSequence。
            .notExists("SELECT 1 FROM business_outbox previous_event "
                + "WHERE previous_event.aggregate_type = business_outbox.aggregate_type "
                + "AND previous_event.aggregate_id = business_outbox.aggregate_id "
                + "AND previous_event.aggregate_sequence < business_outbox.aggregate_sequence "
                // 按事件类型灰度时，未迁移事件仍由旧链路负责，不能阻塞 MQ 已迁移事件。
                + "AND previous_event.event_type IN (" + sqlEventTypeList(migratedEventTypes) + ") "
                + "AND (previous_event.mq_publish_status IS NULL OR previous_event.mq_publish_status <> 'published')")
            .orderByAsc(BusinessOutbox::getAggregateType)
            .orderByAsc(BusinessOutbox::getAggregateId)
            .orderByAsc(BusinessOutbox::getAggregateSequence)
            .last("LIMIT " + Math.max(1, Math.min(limit, 500))));
    }

    /** 旧轮询链路仅扫描尚未迁移的事件，且完全不读取 MQ 发布状态。 */
    public List<BusinessOutbox> listLegacyPending(int limit, java.util.Set<String> migratedEventTypes) {
        LocalDateTime now = LocalDateTime.now();
        java.util.Set<String> excludedFromLegacy = new java.util.LinkedHashSet<>();
        if (migratedEventTypes != null) {
            excludedFromLegacy.addAll(migratedEventTypes);
        }
        excludedFromLegacy.addAll(com.ruoyi.server.mq.BusinessEventRouting.mqRequiredEventTypes());
        return list(new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getLegacyConsumeStatus, STATUS_PENDING)
            .notIn(!excludedFromLegacy.isEmpty(), BusinessOutbox::getEventType, excludedFromLegacy)
            .and(wrapper -> wrapper.isNull(BusinessOutbox::getLegacyClaimUntil)
                .or().le(BusinessOutbox::getLegacyClaimUntil, now))
            .notExists("SELECT 1 FROM business_outbox previous_event "
                + "WHERE previous_event.aggregate_type = business_outbox.aggregate_type "
                + "AND previous_event.aggregate_id = business_outbox.aggregate_id "
                + "AND previous_event.aggregate_sequence < business_outbox.aggregate_sequence "
                // 已迁移事件由 MQ 责任域处理，不能反向阻塞仍由旧链路负责的事件。
                + "AND previous_event.event_type NOT IN (" + sqlEventTypeList(excludedFromLegacy) + ") "
                + "AND (previous_event.legacy_consume_status IS NULL OR previous_event.legacy_consume_status <> 'succeeded')")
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
    public String tryClaimForMq(Long id) {
        LocalDateTime now = LocalDateTime.now();
        String token = UUID.randomUUID().toString();
        boolean claimed = update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_PENDING)
            .and(wrapper -> wrapper.isNull(BusinessOutbox::getMqClaimUntil)
                .or().le(BusinessOutbox::getMqClaimUntil, now))
            .set(BusinessOutbox::getMqClaimToken, token)
            .set(BusinessOutbox::getMqClaimUntil, now.plusSeconds(claimLeaseSeconds())));
        return claimed ? token : null;
    }

    public boolean markMqPublished(Long id, String claimToken) {
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_PENDING)
            .eq(BusinessOutbox::getMqClaimToken, claimToken)
            .set(BusinessOutbox::getMqPublishStatus, STATUS_PUBLISHED)
            .set(BusinessOutbox::getMqPublishedTime, LocalDateTime.now())
            .set(BusinessOutbox::getMqLastError, null)
            .set(BusinessOutbox::getMqClaimToken, null)
            .set(BusinessOutbox::getMqClaimUntil, null));
    }

    public boolean markMqRetry(Long id, String claimToken, String error) {
        BusinessOutbox event = getById(id);
        if (event == null || !STATUS_PENDING.equals(event.getMqPublishStatus())
            || claimToken == null || !claimToken.equals(event.getMqClaimToken())) {
            return false;
        }
        int retry = event.getMqRetryCount() == null ? 1 : event.getMqRetryCount() + 1;
        if (retry >= MAX_RETRY_COUNT) {
            // 死信不再无限占用消费线程。事件保留错误和顺序信息，等待人工核对业务事实后重试，
            // 不允许消费者静默跳过或直接丢弃。
            boolean movedToDeadLetter = update(new LambdaUpdateWrapper<BusinessOutbox>()
                .eq(BusinessOutbox::getId, id)
                .eq(BusinessOutbox::getMqPublishStatus, STATUS_PENDING)
                .eq(BusinessOutbox::getMqClaimToken, claimToken)
                .set(BusinessOutbox::getMqPublishStatus, STATUS_DEAD_LETTER)
                .set(BusinessOutbox::getMqRetryCount, retry)
                .set(BusinessOutbox::getMqNextRetryTime, null)
                .set(BusinessOutbox::getMqLastError, abbreviate(error, 1000))
                .set(BusinessOutbox::getMqClaimToken, null)
                .set(BusinessOutbox::getMqClaimUntil, null));
            if (movedToDeadLetter) {
                appendDeadLetterAlert(event, error);
            }
            return movedToDeadLetter;
        }
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_PENDING)
            .eq(BusinessOutbox::getMqClaimToken, claimToken)
            .set(BusinessOutbox::getMqRetryCount, retry)
            .set(BusinessOutbox::getMqNextRetryTime, LocalDateTime.now().plusSeconds(Math.min(300, retry * 15L)))
            .set(BusinessOutbox::getMqLastError, abbreviate(error, 1000))
            .set(BusinessOutbox::getMqClaimToken, null)
            .set(BusinessOutbox::getMqClaimUntil, null));
    }

    /** 不可路由或契约非法的事件不能反复占用 Relay，应立即进入可见发布死信。 */
    public boolean markMqDeadLetter(Long id, String claimToken, String error) {
        BusinessOutbox event = getById(id);
        if (event == null || !STATUS_PENDING.equals(event.getMqPublishStatus())
            || claimToken == null || !claimToken.equals(event.getMqClaimToken())) {
            return false;
        }
        boolean moved = update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_PENDING)
            .eq(BusinessOutbox::getMqClaimToken, claimToken)
            .set(BusinessOutbox::getMqPublishStatus, STATUS_DEAD_LETTER)
            .set(BusinessOutbox::getMqNextRetryTime, null)
            .set(BusinessOutbox::getMqLastError, abbreviate(error, 1000))
            .set(BusinessOutbox::getMqClaimToken, null)
            .set(BusinessOutbox::getMqClaimUntil, null));
        if (moved) {
            appendDeadLetterAlert(event, error);
        }
        return moved;
    }

    public String tryClaimForLegacy(Long id) {
        LocalDateTime now = LocalDateTime.now();
        String token = UUID.randomUUID().toString();
        boolean claimed = update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id).eq(BusinessOutbox::getLegacyConsumeStatus, STATUS_PENDING)
            .and(wrapper -> wrapper.isNull(BusinessOutbox::getLegacyClaimUntil).or().le(BusinessOutbox::getLegacyClaimUntil, now))
            .set(BusinessOutbox::getLegacyClaimToken, token)
            .set(BusinessOutbox::getLegacyClaimUntil, now.plusSeconds(claimLeaseSeconds())));
        return claimed ? token : null;
    }

    public boolean markLegacySucceeded(Long id, String claimToken) {
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id).eq(BusinessOutbox::getLegacyConsumeStatus, STATUS_PENDING)
            .eq(BusinessOutbox::getLegacyClaimToken, claimToken)
            .set(BusinessOutbox::getLegacyConsumeStatus, "succeeded")
            .set(BusinessOutbox::getLegacyConsumedTime, LocalDateTime.now())
            .set(BusinessOutbox::getLegacyLastError, null)
            .set(BusinessOutbox::getLegacyClaimToken, null).set(BusinessOutbox::getLegacyClaimUntil, null));
    }

    public boolean markLegacyRetry(Long id, String claimToken, String error) {
        BusinessOutbox event = getById(id);
        if (event == null || !claimToken.equals(event.getLegacyClaimToken()) || !STATUS_PENDING.equals(event.getLegacyConsumeStatus())) {
            return false;
        }
        int retry = event.getLegacyRetryCount() == null ? 1 : event.getLegacyRetryCount() + 1;
        String status = retry >= MAX_RETRY_COUNT ? STATUS_DEAD_LETTER : STATUS_PENDING;
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id).eq(BusinessOutbox::getLegacyConsumeStatus, STATUS_PENDING)
            .eq(BusinessOutbox::getLegacyClaimToken, claimToken)
            .set(BusinessOutbox::getLegacyConsumeStatus, status).set(BusinessOutbox::getLegacyRetryCount, retry)
            .set(BusinessOutbox::getLegacyLastError, abbreviate(error, 1000))
            .set(BusinessOutbox::getLegacyClaimToken, null)
            // legacy 表没有独立 next_retry_time，claim_until 在未持有 token 时仅表达退避到期时间。
            .set(BusinessOutbox::getLegacyClaimUntil,
                STATUS_DEAD_LETTER.equals(status) ? null : LocalDateTime.now().plusSeconds(Math.min(300, retry * 15L))));
    }

    /**
     * 仅允许人工将死信事件重新放回待发布队列。保留原始幂等键和聚合序号，
     * 因此人工重试不会创建第二条业务事件，也不会破坏同一聚合的处理顺序。
     */
    public boolean retryDeadLetter(Long id) {
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_DEAD_LETTER)
            .set(BusinessOutbox::getMqPublishStatus, STATUS_PENDING)
            .set(BusinessOutbox::getMqRetryCount, 0)
            .set(BusinessOutbox::getMqNextRetryTime, LocalDateTime.now())
            .set(BusinessOutbox::getMqLastError, null));
    }

    /** 由人工重试请求创建事务调用，不能直接变为 pending，避免 Dispatcher 发布前崩溃造成事件消失。 */
    public boolean markMqRetryRequested(Long id) {
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_DEAD_LETTER)
            .set(BusinessOutbox::getMqPublishStatus, STATUS_RETRY_REQUESTED)
            .set(BusinessOutbox::getMqNextRetryTime, null)
            .set(BusinessOutbox::getMqClaimToken, null)
            .set(BusinessOutbox::getMqClaimUntil, null));
    }

    /** Retry Dispatcher 在 Publisher Confirm 成功后完成最终状态迁移。 */
    public boolean markMqPublishedFromRetryRequest(Long id) {
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_RETRY_REQUESTED)
            .set(BusinessOutbox::getMqPublishStatus, STATUS_PUBLISHED)
            .set(BusinessOutbox::getMqPublishedTime, LocalDateTime.now())
            .set(BusinessOutbox::getMqRetryCount, 0)
            .set(BusinessOutbox::getMqLastError, null)
            .set(BusinessOutbox::getMqClaimToken, null)
            .set(BusinessOutbox::getMqClaimUntil, null));
    }

    /**
     * Retry Dispatcher 自身达到发布上限时，把 Outbox 恢复为可见死信。不能停留在
     * retry_requested，否则管理端会看到“请求中”但已经没有任何自动投递者。
     */
    public boolean markMqRetryRequestDeadLetter(Long id, String error) {
        return update(new LambdaUpdateWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getId, id)
            .eq(BusinessOutbox::getMqPublishStatus, STATUS_RETRY_REQUESTED)
            .set(BusinessOutbox::getMqPublishStatus, STATUS_DEAD_LETTER)
            .set(BusinessOutbox::getMqNextRetryTime, null)
            .set(BusinessOutbox::getMqLastError, abbreviate(error, 1000))
            .set(BusinessOutbox::getMqClaimToken, null)
            .set(BusinessOutbox::getMqClaimUntil, null));
    }

    /**
     * 返回已经停止自动消费的死信事件。这里只暴露事件事实、重试次数与最后错误，
     * 不在查询时改变状态，避免管理端浏览行为意外触发业务消息重复投递。
     */
    /**
     * 管理端重试消费者死信时按 eventId 回查不可变 Outbox 事实。
     * 不允许管理端传入或修改正文、事件类型、幂等键和聚合序号，避免人工操作破坏顺序约束。
     */
    public BusinessOutbox getByEventId(String eventId) {
        if (eventId == null || eventId.isBlank()) {
            return null;
        }
        return getOne(new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getEventId, eventId)
            .last("LIMIT 1"), false);
    }
    /**
     * 查询同一聚合的全部前序事件，供关键消费者做数据库级顺序确认。
     *
     * <p>不能只查询已发布事件：人工补发、异常状态或错误配置都可能造成前序事件尚未发布或已死信，
     * 这些状态必须明确阻塞后序事件，而不是被顺序检查遗漏。</p>
     */
    public List<BusinessOutbox> listAggregatePredecessors(String aggregateType, Long aggregateId, Long aggregateSequence) {
        if (aggregateType == null || aggregateType.isBlank() || aggregateId == null || aggregateSequence == null) {
            return List.of();
        }
        return list(new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getAggregateType, aggregateType)
            .eq(BusinessOutbox::getAggregateId, aggregateId)
            .lt(BusinessOutbox::getAggregateSequence, aggregateSequence)
            .orderByAsc(BusinessOutbox::getAggregateSequence)
            .orderByAsc(BusinessOutbox::getId));
    }

    /** 兼容已有调用方；新顺序校验应使用 {@link #listAggregatePredecessors(String, Long, Long)}。 */
    public List<BusinessOutbox> listPublishedPredecessors(String aggregateType, Long aggregateId, Long aggregateSequence) {
        return listAggregatePredecessors(aggregateType, aggregateId, aggregateSequence).stream()
            .filter(event -> STATUS_PUBLISHED.equals(event.getMqPublishStatus()))
            .toList();
    }/**
     * 管理端按聚合顺序读取已经产生的 Outbox 事实，用于按原始顺序人工重试消费者死信。
     * 该查询不会生成新事件，也不会修改原始 payload、幂等键和聚合序号。
     */
    public List<BusinessOutbox> listByAggregate(String aggregateType, Long aggregateId, int limit) {
        if (aggregateType == null || aggregateType.isBlank() || aggregateId == null) {
            return List.of();
        }
        return list(new LambdaQueryWrapper<BusinessOutbox>()
            .eq(BusinessOutbox::getAggregateType, aggregateType)
            .eq(BusinessOutbox::getAggregateId, aggregateId)
            .orderByAsc(BusinessOutbox::getAggregateSequence)
            .orderByAsc(BusinessOutbox::getId)
            .last("LIMIT " + Math.max(1, Math.min(limit, 500))));
    }

    public IPage<BusinessOutbox> pageDeadLetters(Integer pageNum, Integer pageSize) {
        int current = Math.max(1, pageNum == null ? 1 : pageNum);
        int size = Math.max(1, Math.min(100, pageSize == null ? 20 : pageSize));
        return page(new Page<>(current, size), new LambdaQueryWrapper<BusinessOutbox>()
            .in(BusinessOutbox::getMqPublishStatus, List.of(STATUS_DEAD_LETTER, STATUS_RETRY_REQUESTED))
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
     * 迁移集合已经在启动时按注册表校验；这里仍做 SQL 字面量转义，避免配置或测试数据进入原始 SQL 时破坏查询。
     */
    private String sqlEventTypeList(java.util.Set<String> eventTypes) {
        if (eventTypes == null || eventTypes.isEmpty()) {
            return "''";
        }
        return eventTypes.stream()
            .map(value -> "'" + value.replace("'", "''") + "'")
            .sorted()
            .collect(java.util.stream.Collectors.joining(","));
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

    private long claimLeaseSeconds() {
        if (mqProperties == null || mqProperties.getConsumerClaimLeaseMs() <= 0) {
            return CLAIM_LEASE_SECONDS;
        }
        return Math.max(1L, (mqProperties.getConsumerClaimLeaseMs() + 999L) / 1000L);
    }
}
