package com.ruoyi.server.mq;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.service.IBusinessOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** 将人工重试请求转换成指定责任域的一次可靠重投。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BusinessEventRetryRequestService extends ServiceImpl<BusinessEventRetryRequestMapper, BusinessEventRetryRequest> {
    /** 不是消费者名称，而是 Outbox 发布死信的稳定重试责任域。 */
    public static final String OUTBOX_PUBLISHER = "outbox-publisher";
    public static final String STATUS_REQUESTED = "retry_requested";
    public static final String STATUS_PROCESSING = "processing";
    public static final String STATUS_PUBLISHED = "retry_published";
    /** Dispatcher 发布失败达到上限后的最终可见状态，须由管理员显式重新发起。 */
    public static final String STATUS_DEAD_LETTER = "dead_letter";
    private static final long CLAIM_LEASE_SECONDS = 300L;

    private final IBusinessOutboxService outboxService;
    private final BusinessEventConsumeLogService consumeLogService;
    private final ObjectProvider<BusinessEventPublisher> publisherProvider;
    private final ObjectMapper objectMapper;
    private final DistMqProperties properties;

    @Transactional
    public boolean request(BusinessEventConsumeLog consumeLog, String requestedBy) {
        if (consumeLog == null || !BusinessEventConsumeLogService.STATUS_DEAD_LETTER.equals(consumeLog.getConsumeStatus())) {
            return false;
        }
        BusinessOutbox outbox = outboxService.getByEventId(consumeLog.getEventId());
        if (outbox == null || !BusinessEventRouting.consumerNames().contains(consumeLog.getConsumerName())) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        BusinessEventRetryRequest request = getOne(new LambdaQueryWrapper<BusinessEventRetryRequest>()
            .eq(BusinessEventRetryRequest::getEventId, consumeLog.getEventId())
            .eq(BusinessEventRetryRequest::getConsumerName, consumeLog.getConsumerName()).last("LIMIT 1"), false);
        if (request != null) {
            if (STATUS_REQUESTED.equals(request.getRetryStatus())
                || (STATUS_PROCESSING.equals(request.getRetryStatus())
                    && request.getClaimUntil() != null && request.getClaimUntil().isAfter(now))) {
                // 并发点击只返回已有请求，绝不能清空正在使用的 claim token。
                return true;
            }
            boolean isNewDeadLetterCycle = STATUS_PUBLISHED.equals(request.getRetryStatus())
                && consumeLog.getDeadLetterTime() != null && request.getPublishedTime() != null
                && consumeLog.getDeadLetterTime().isAfter(request.getPublishedTime());
            if (STATUS_PUBLISHED.equals(request.getRetryStatus()) && !isNewDeadLetterCycle) {
                return false;
            }
            LambdaUpdateWrapper<BusinessEventRetryRequest> reset = new LambdaUpdateWrapper<BusinessEventRetryRequest>()
                .eq(BusinessEventRetryRequest::getId, request.getId());
            if (STATUS_PROCESSING.equals(request.getRetryStatus())) {
                // 已过期的 Dispatcher 租约可被管理员接管；有效租约在上面已经直接返回。
                reset.eq(BusinessEventRetryRequest::getRetryStatus, STATUS_PROCESSING)
                    .and(wrapper -> wrapper.isNull(BusinessEventRetryRequest::getClaimUntil)
                        .or().le(BusinessEventRetryRequest::getClaimUntil, now));
            } else if (STATUS_PUBLISHED.equals(request.getRetryStatus())) {
                reset.eq(BusinessEventRetryRequest::getRetryStatus, STATUS_PUBLISHED)
                    .lt(BusinessEventRetryRequest::getPublishedTime, consumeLog.getDeadLetterTime());
            } else {
                reset.eq(BusinessEventRetryRequest::getRetryStatus, STATUS_DEAD_LETTER);
            }
            return update(reset
                .set(BusinessEventRetryRequest::getRetryStatus, STATUS_REQUESTED).set(BusinessEventRetryRequest::getNextRetryTime, now)
                .set(BusinessEventRetryRequest::getRetryCount, 0)
                .set(BusinessEventRetryRequest::getLastError, null).set(BusinessEventRetryRequest::getClaimToken, null)
                .set(BusinessEventRetryRequest::getClaimUntil, null).set(BusinessEventRetryRequest::getRequestedBy, requestedBy)
                .set(BusinessEventRetryRequest::getRequestedTime, now).set(BusinessEventRetryRequest::getUpdateTime, now));
        }
        request = new BusinessEventRetryRequest();
        request.setEventId(consumeLog.getEventId()); request.setConsumerName(consumeLog.getConsumerName());
        request.setAggregateType(outbox.getAggregateType()); request.setAggregateId(outbox.getAggregateId());
        request.setAggregateSequence(outbox.getAggregateSequence()); request.setRetryStatus(STATUS_REQUESTED);
        request.setRetryCount(0); request.setRequestedBy(requestedBy); request.setRequestedTime(now); request.setNextRetryTime(now);
        request.setCreateTime(now); request.setUpdateTime(now);
        try { return save(request); } catch (DuplicateKeyException ignored) { return false; }
    }

    /**
     * Outbox 发布死信不能在 HTTP 请求中直接复位为 pending。先持久化 retry_requested，
     * Dispatcher 收到 Publisher Confirm 后才更新为 published，进程在两者之间退出也不会丢失重试。
     */
    @Transactional
    public boolean requestOutboxPublishRetry(BusinessOutbox outbox, String requestedBy) {
        if (outbox == null || !IBusinessOutboxService.STATUS_DEAD_LETTER.equals(outbox.getMqPublishStatus())) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        BusinessEventRetryRequest existing = getOne(new LambdaQueryWrapper<BusinessEventRetryRequest>()
            .eq(BusinessEventRetryRequest::getEventId, outbox.getEventId())
            .eq(BusinessEventRetryRequest::getConsumerName, OUTBOX_PUBLISHER).last("LIMIT 1"), false);
        if (existing != null && (STATUS_REQUESTED.equals(existing.getRetryStatus())
            || (STATUS_PROCESSING.equals(existing.getRetryStatus())
                && existing.getClaimUntil() != null && existing.getClaimUntil().isAfter(now)))) {
            return true;
        }
        if (existing == null) {
            existing = new BusinessEventRetryRequest();
            existing.setEventId(outbox.getEventId());
            existing.setConsumerName(OUTBOX_PUBLISHER);
            existing.setAggregateType(outbox.getAggregateType());
            existing.setAggregateId(outbox.getAggregateId());
            existing.setAggregateSequence(outbox.getAggregateSequence());
            // 新建记录先以终态占位，再通过下面的 CAS 统一切换到 retry_requested；
            // 不能保存 NULL 状态后依赖 SQL IN(NULL) 匹配，因为 SQL 三值逻辑不会命中。
            existing.setRetryStatus(STATUS_DEAD_LETTER);
            existing.setRetryCount(0); existing.setCreateTime(now);
            try {
                save(existing);
            } catch (DuplicateKeyException ignored) {
                return false;
            }
        }
        LambdaUpdateWrapper<BusinessEventRetryRequest> reset = new LambdaUpdateWrapper<BusinessEventRetryRequest>()
            .eq(BusinessEventRetryRequest::getId, existing.getId());
        if (STATUS_PROCESSING.equals(existing.getRetryStatus())) {
            reset.eq(BusinessEventRetryRequest::getRetryStatus, STATUS_PROCESSING)
                .and(wrapper -> wrapper.isNull(BusinessEventRetryRequest::getClaimUntil)
                    .or().le(BusinessEventRetryRequest::getClaimUntil, now));
        } else {
            // Outbox 当前仍是 dead_letter，历史 retry_published 不能再被错误复位为新请求。
            reset.eq(BusinessEventRetryRequest::getRetryStatus, STATUS_DEAD_LETTER);
        }
        boolean requestUpdated = update(reset
            .set(BusinessEventRetryRequest::getRetryStatus, STATUS_REQUESTED)
            .set(BusinessEventRetryRequest::getNextRetryTime, now)
            .set(BusinessEventRetryRequest::getLastError, null)
            .set(BusinessEventRetryRequest::getClaimToken, null)
            .set(BusinessEventRetryRequest::getClaimUntil, null)
            .set(BusinessEventRetryRequest::getRequestedBy, requestedBy)
            .set(BusinessEventRetryRequest::getRequestedTime, now)
            .set(BusinessEventRetryRequest::getUpdateTime, now));
        if (!requestUpdated || !outboxService.markMqRetryRequested(outbox.getId())) {
            throw new IllegalStateException("Outbox 发布死信状态已变化，拒绝创建重试请求");
        }
        return true;
    }

    @Scheduled(fixedDelayString = "${dist.mq.relay-fixed-delay-ms:3000}")
    public void dispatchRequestedRetries() {
        if (!properties.isEnabled() || !properties.isPublisherEnabled()) return;
        BusinessEventPublisher publisher = publisherProvider.getIfAvailable();
        if (publisher == null) return;
        for (BusinessEventRetryRequest request : listClaimable(50)) {
            String token = tryClaim(request.getId());
            if (token == null) continue;
            try {
                BusinessOutbox outbox = outboxService.getByEventId(request.getEventId());
                if (outbox == null) throw new IllegalStateException("原始 Outbox 事件不存在");
                if (!OUTBOX_PUBLISHER.equals(request.getConsumerName())
                    && consumeLogService.hasUnresolvedAggregatePredecessor(outbox, request.getConsumerName())) {
                    deferForAggregatePredecessor(request.getId(), token);
                    continue;
                }
                if (OUTBOX_PUBLISHER.equals(request.getConsumerName())) {
                    // 上次进程可能已收到 Confirm 并写入 Outbox，但尚未来得及关闭 retry request；
                    // 此时只收敛请求状态，绝不再次发布同一事件。
                    if (!IBusinessOutboxService.STATUS_PUBLISHED.equals(outbox.getMqPublishStatus())) {
                        if (!IBusinessOutboxService.STATUS_RETRY_REQUESTED.equals(outbox.getMqPublishStatus())) {
                            throw new IllegalStateException("Outbox 发布重试状态已变化，拒绝覆盖");
                        }
                        publisher.publish(BusinessEventEnvelope.fromOutbox(outbox, objectMapper));
                        if (!outboxService.markMqPublishedFromRetryRequest(outbox.getId())) {
                            throw new IllegalStateException("Outbox 发布重试状态已变化，拒绝覆盖");
                        }
                    }
                } else {
                    publisher.publishToConsumer(BusinessEventEnvelope.fromOutbox(outbox, objectMapper), request.getConsumerName());
                }
                if (!markPublished(request.getId(), token)) {
                    throw new IllegalStateException("重试请求发布状态更新失败");
                }
            } catch (Exception exception) {
                markRequestedAgain(request.getId(), token, exception.getMessage());
                log.error("消费者死信重试请求发布失败，eventId={}, consumer={}", request.getEventId(), request.getConsumerName(), exception);
            }
        }
    }

    private List<BusinessEventRetryRequest> listClaimable(int limit) {
        LocalDateTime now = LocalDateTime.now();
        return list(new LambdaQueryWrapper<BusinessEventRetryRequest>()
            .in(BusinessEventRetryRequest::getRetryStatus, List.of(STATUS_REQUESTED, STATUS_PROCESSING))
            .and(w -> w.eq(BusinessEventRetryRequest::getRetryStatus, STATUS_REQUESTED)
                .and(x -> x.isNull(BusinessEventRetryRequest::getNextRetryTime).or().le(BusinessEventRetryRequest::getNextRetryTime, now))
                .or().eq(BusinessEventRetryRequest::getRetryStatus, STATUS_PROCESSING)
                .and(x -> x.isNull(BusinessEventRetryRequest::getClaimUntil).or().le(BusinessEventRetryRequest::getClaimUntil, now)))
            .orderByAsc(BusinessEventRetryRequest::getAggregateType).orderByAsc(BusinessEventRetryRequest::getAggregateId)
            .orderByAsc(BusinessEventRetryRequest::getAggregateSequence).last("LIMIT " + Math.max(1, Math.min(100, limit))));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String tryClaim(Long id) {
        LocalDateTime now = LocalDateTime.now(); String token = UUID.randomUUID().toString();
        boolean claimed = update(new LambdaUpdateWrapper<BusinessEventRetryRequest>().eq(BusinessEventRetryRequest::getId, id)
            .in(BusinessEventRetryRequest::getRetryStatus, List.of(STATUS_REQUESTED, STATUS_PROCESSING))
            .and(w -> w.eq(BusinessEventRetryRequest::getRetryStatus, STATUS_REQUESTED)
                .and(x -> x.isNull(BusinessEventRetryRequest::getNextRetryTime).or().le(BusinessEventRetryRequest::getNextRetryTime, now))
                .or().eq(BusinessEventRetryRequest::getRetryStatus, STATUS_PROCESSING)
                .and(x -> x.isNull(BusinessEventRetryRequest::getClaimUntil).or().le(BusinessEventRetryRequest::getClaimUntil, now)))
            .set(BusinessEventRetryRequest::getRetryStatus, STATUS_PROCESSING).set(BusinessEventRetryRequest::getClaimToken, token)
            .set(BusinessEventRetryRequest::getClaimUntil, now.plusSeconds(CLAIM_LEASE_SECONDS)).set(BusinessEventRetryRequest::getUpdateTime, now));
        return claimed ? token : null;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markPublished(Long id, String token) {
        return update(new LambdaUpdateWrapper<BusinessEventRetryRequest>().eq(BusinessEventRetryRequest::getId, id)
            .eq(BusinessEventRetryRequest::getRetryStatus, STATUS_PROCESSING).eq(BusinessEventRetryRequest::getClaimToken, token)
            .set(BusinessEventRetryRequest::getRetryStatus, STATUS_PUBLISHED).set(BusinessEventRetryRequest::getPublishedTime, LocalDateTime.now())
            .set(BusinessEventRetryRequest::getClaimToken, null).set(BusinessEventRetryRequest::getClaimUntil, null)
            .set(BusinessEventRetryRequest::getUpdateTime, LocalDateTime.now()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markRequestedAgain(Long id, String token, String error) {
        BusinessEventRetryRequest request = getById(id);
        if (request == null || !STATUS_PROCESSING.equals(request.getRetryStatus()) || !token.equals(request.getClaimToken())) {
            return false;
        }
        int retryCount = (request.getRetryCount() == null ? 0 : request.getRetryCount()) + 1;
        boolean terminal = retryCount >= Math.max(1, properties.getRetryRequestMaxRetryCount());
        String message = error == null ? "重试发布失败" : error.substring(0, Math.min(2000, error.length()));
        boolean updated = update(new LambdaUpdateWrapper<BusinessEventRetryRequest>().eq(BusinessEventRetryRequest::getId, id)
            .eq(BusinessEventRetryRequest::getRetryStatus, STATUS_PROCESSING).eq(BusinessEventRetryRequest::getClaimToken, token)
            .set(BusinessEventRetryRequest::getRetryStatus, terminal ? STATUS_DEAD_LETTER : STATUS_REQUESTED)
            .set(BusinessEventRetryRequest::getRetryCount, retryCount)
            .set(BusinessEventRetryRequest::getNextRetryTime, terminal ? null : LocalDateTime.now().plusSeconds(30))
            .set(BusinessEventRetryRequest::getLastError, message)
            .set(BusinessEventRetryRequest::getClaimToken, null).set(BusinessEventRetryRequest::getClaimUntil, null)
            .set(BusinessEventRetryRequest::getUpdateTime, LocalDateTime.now()));
        if (updated && terminal && OUTBOX_PUBLISHER.equals(request.getConsumerName())) {
            BusinessOutbox outbox = outboxService.getByEventId(request.getEventId());
            if (outbox == null || !outboxService.markMqRetryRequestDeadLetter(outbox.getId(), message)) {
                throw new IllegalStateException("Outbox 发布重试最终死信状态更新失败");
            }
        }
        return updated;
    }

    /** 前序事件尚未成功不是当前事件发布失败，不消耗人工重试次数，只做短暂延后。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean deferForAggregatePredecessor(Long id, String token) {
        return update(new LambdaUpdateWrapper<BusinessEventRetryRequest>().eq(BusinessEventRetryRequest::getId, id)
            .eq(BusinessEventRetryRequest::getRetryStatus, STATUS_PROCESSING)
            .eq(BusinessEventRetryRequest::getClaimToken, token)
            .set(BusinessEventRetryRequest::getRetryStatus, STATUS_REQUESTED)
            .set(BusinessEventRetryRequest::getNextRetryTime,
                LocalDateTime.now().plusNanos(properties.getProcessingLeaseRetryDelayMs() * 1_000_000L))
            .set(BusinessEventRetryRequest::getLastError, "等待同一聚合的前序消费者事件成功")
            .set(BusinessEventRetryRequest::getClaimToken, null)
            .set(BusinessEventRetryRequest::getClaimUntil, null)
            .set(BusinessEventRetryRequest::getUpdateTime, LocalDateTime.now()));
    }
}
