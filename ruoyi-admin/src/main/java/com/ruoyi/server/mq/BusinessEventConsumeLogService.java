package com.ruoyi.server.mq;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.service.IBusinessOutboxService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 消费幂等台账。
 *
 * <p>成功状态必须与业务副作用在一个本地事务内提交；即使数据库提交后 RabbitMQ ACK 前进程退出，
 * 消息重投时也会被该台账识别为已完成，从而避免重复入账、重复生成任务或重复创建站内通知。</p>
 */
@Service
@Slf4j
public class BusinessEventConsumeLogService extends ServiceImpl<BusinessEventConsumeLogMapper, BusinessEventConsumeLog> {
    public static final String STATUS_PROCESSING = "processing";
    public static final String STATUS_SUCCEEDED = "succeeded";
    public static final String STATUS_FAILED = "failed";
    public static final String STATUS_DEAD_LETTER = "dead_letter";

    private final BusinessEventConsumeClaimService claimService;
    private final DistMqProperties properties;
    private final IBusinessOutboxService businessOutboxService;

    public BusinessEventConsumeLogService(BusinessEventConsumeClaimService claimService, DistMqProperties properties,
                                          IBusinessOutboxService businessOutboxService) {
        this.claimService = claimService;
        this.properties = properties;
        this.businessOutboxService = businessOutboxService;
    }

    /**
     * 取得租约后，在同一事务内执行业务 Handler 与成功状态更新。
     *
     * @return {@code false} 表示该消费者已成功处理过该事件，调用方可直接 ACK。
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean consumeOnce(BusinessEventEnvelope event, BusinessEventHandler handler, String messageId) throws Exception {
        return consumeOnce(event, handler, messageId, false);
    }

    /** 手工重试消息携带不可伪造的内部 header，只有其实际到达消费者时才允许重新打开 dead_letter 台账。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean consumeOnce(BusinessEventEnvelope event, BusinessEventHandler handler, String messageId,
                               boolean manualRetry) throws Exception {
        BusinessEventConsumeClaimService.ConsumeClaimResult claim = claimService.tryClaim(
            event, handler.consumerName(), messageId, manualRetry);
        BusinessEventConsumeClaimService.ConsumeDecision decision = claim.decision();
        if (decision == BusinessEventConsumeClaimService.ConsumeDecision.ALREADY_SUCCEEDED
            || decision == BusinessEventConsumeClaimService.ConsumeDecision.ALREADY_DEAD_LETTERED) {
            return false;
        }
        if (decision == BusinessEventConsumeClaimService.ConsumeDecision.IN_PROGRESS) {
            throw new BusinessEventProcessingException(event.getEventId(), handler.consumerName());
        }
        LocalDateTime now = LocalDateTime.now();
        try {
            handler.handle(event);
        } catch (BusinessEventProcessingException exception) {
            // Handler 已经持有本次消费 token。保留 token 交给消息入口做 CAS 延后，不能按普通失败计数。
            throw new BusinessEventClaimedProcessingException(claim.claimToken(), exception);
        } catch (Exception exception) {
            throw new BusinessEventClaimedFailureException(claim.claimToken(), exception);
        }
        boolean completed = update(new LambdaUpdateWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getEventId, event.getEventId())
            .eq(BusinessEventConsumeLog::getConsumerName, handler.consumerName())
            .eq(BusinessEventConsumeLog::getConsumeStatus, STATUS_PROCESSING)
            .eq(BusinessEventConsumeLog::getClaimToken, claim.claimToken())
            .set(BusinessEventConsumeLog::getConsumeStatus, STATUS_SUCCEEDED)
            .set(BusinessEventConsumeLog::getConsumedTime, now)
            .set(BusinessEventConsumeLog::getLastError, null)
            .set(BusinessEventConsumeLog::getErrorMessage, null)
            .set(BusinessEventConsumeLog::getNextRetryTime, null)
            .set(BusinessEventConsumeLog::getClaimUntil, null)
            .set(BusinessEventConsumeLog::getClaimToken, null)
            .set(BusinessEventConsumeLog::getUpdatedTime, now));
        if (!completed) {
            throw new IllegalStateException("业务事件消费租约已丢失，拒绝确认消息");
        }
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int markFailure(BusinessEventEnvelope event, String consumerName, String messageId, String claimToken, String error) {
        BusinessEventConsumeLog consumeLog = find(event.getEventId(), consumerName);
        LocalDateTime now = LocalDateTime.now();
        if (consumeLog == null || claimToken == null || !claimToken.equals(consumeLog.getClaimToken())) {
            return -1;
        }
        int retryCount = (consumeLog.getRetryCount() == null ? 0 : consumeLog.getRetryCount()) + 1;
        long retryDelayMs = properties.retryDelayMsFor(retryCount);
        boolean updated = update(new LambdaUpdateWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getId, consumeLog.getId())
            .eq(BusinessEventConsumeLog::getClaimToken, claimToken)
            .set(BusinessEventConsumeLog::getConsumeStatus, STATUS_FAILED)
            .set(BusinessEventConsumeLog::getMessageId, messageId)
            .set(BusinessEventConsumeLog::getRetryCount, retryCount)
            .set(BusinessEventConsumeLog::getLastError, abbreviate(error, 2000))
            .set(BusinessEventConsumeLog::getErrorMessage, abbreviate(error, 1000))
            .set(BusinessEventConsumeLog::getNextRetryTime, now.plusNanos(Math.max(0L, retryDelayMs) * 1_000_000L))
            .set(BusinessEventConsumeLog::getClaimUntil, null)
            .set(BusinessEventConsumeLog::getUpdatedTime, now));
        return updated ? retryCount : -1;
    }

    /** 延迟消息确认发布后再释放 token；发布失败时原消息会重新入队，租约仍可安全接管。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean releaseFailedLease(String eventId, String consumerName, String claimToken) {
        return update(new LambdaUpdateWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getEventId, eventId)
            .eq(BusinessEventConsumeLog::getConsumerName, consumerName)
            .eq(BusinessEventConsumeLog::getConsumeStatus, STATUS_FAILED)
            .eq(BusinessEventConsumeLog::getClaimToken, claimToken)
            .set(BusinessEventConsumeLog::getClaimToken, null)
            .set(BusinessEventConsumeLog::getUpdatedTime, LocalDateTime.now()));
    }

    /** 当前序事件尚未完成时，仅持有当前租约的实例可以标记延后，不把正常顺序等待计入失败次数。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markDeferred(BusinessEventEnvelope event, String consumerName, String messageId, String claimToken,
                                String reason, long retryDelayMs) {
        if (claimToken == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        return update(new LambdaUpdateWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getEventId, event.getEventId())
            .eq(BusinessEventConsumeLog::getConsumerName, consumerName)
            .eq(BusinessEventConsumeLog::getConsumeStatus, STATUS_PROCESSING)
            .eq(BusinessEventConsumeLog::getClaimToken, claimToken)
            .set(BusinessEventConsumeLog::getConsumeStatus, STATUS_FAILED)
            .set(BusinessEventConsumeLog::getMessageId, messageId)
            .set(BusinessEventConsumeLog::getNextRetryTime, now.plusNanos(Math.max(0L, retryDelayMs) * 1_000_000L))
            .set(BusinessEventConsumeLog::getLastError, abbreviate(reason, 2000))
            .set(BusinessEventConsumeLog::getErrorMessage, abbreviate(reason, 1000))
            // token 保留到定向重试 Confirm 成功后再释放，发布失败时原消息仍可安全重新入队。
            .set(BusinessEventConsumeLog::getClaimUntil, null)
            .set(BusinessEventConsumeLog::getUpdatedTime, now));
    }

    /** 顺序等待也必须先认领当前事件，避免无 token 的状态写入覆盖其他实例。 */
    public BusinessEventConsumeClaimService.ConsumeClaimResult tryClaimForDeferral(
        BusinessEventEnvelope event, String consumerName, String messageId) {
        return claimService.tryClaim(event, consumerName, messageId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markDeadLetter(String eventId, String consumerName, String claimToken, String error) {
        LocalDateTime now = LocalDateTime.now();
        return update(new LambdaUpdateWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getEventId, eventId)
            .eq(BusinessEventConsumeLog::getConsumerName, consumerName)
            .eq(BusinessEventConsumeLog::getClaimToken, claimToken)
            .set(BusinessEventConsumeLog::getConsumeStatus, STATUS_DEAD_LETTER)
            .set(BusinessEventConsumeLog::getLastError, abbreviate(error, 2000))
            .set(BusinessEventConsumeLog::getErrorMessage, abbreviate(error, 1000))
            .set(BusinessEventConsumeLog::getNextRetryTime, null)
            .set(BusinessEventConsumeLog::getClaimUntil, null)
            .set(BusinessEventConsumeLog::getClaimToken, null)
            .set(BusinessEventConsumeLog::getDeadLetterTime, now)
            .set(BusinessEventConsumeLog::getUpdatedTime, now));
    }

    /**
     * 对财务、分佣和收益投影执行数据库级前序确认。单消费者和 prefetch=1 只能保证正常路径的队列顺序，
     * 事件进入延迟重试后仍必须依靠该校验阻止后序台账先落库。
     */
    public AggregateSequenceState checkAggregateSequence(BusinessEventEnvelope event, String consumerName) {
        if (!BusinessEventRouting.requiresAggregateSequence(consumerName)) {
            return AggregateSequenceState.ready();
        }
        if (event.getAggregateType() != null && event.getAggregateId() != null && event.getAggregateSequence() != null) {
            for (BusinessOutbox predecessor : businessOutboxService.listAggregatePredecessors(
                event.getAggregateType(), event.getAggregateId(), event.getAggregateSequence())) {
                // 同一聚合可能同时产生通知、财务和收益事件；当前消费者不订阅的事件不能阻塞自己的业务链路。
                if (!BusinessEventRouting.eventTypes(consumerName).contains(predecessor.getEventType())) {
                    continue;
                }
                // CONTRACT_ARCHIVE_REQUESTED 等必投命令不在灰度集合中，但旧链路已经被明确排除，
                // 因此必须与已迁移事件一样读取 MQ 发布/消费状态，不能误判为 legacy pending。
                boolean mqPath = properties.isMigratedEventType(predecessor.getEventType())
                    || BusinessEventRouting.mqRequiredEventTypes().contains(predecessor.getEventType());
                if (!mqPath) {
                    if (!IBusinessOutboxService.STATUS_SUCCEEDED.equals(predecessor.getLegacyConsumeStatus())) {
                        if (IBusinessOutboxService.STATUS_DEAD_LETTER.equals(predecessor.getLegacyConsumeStatus())) {
                            return AggregateSequenceState.blockedByDeadLetter(predecessor.getEventId());
                        }
                        return AggregateSequenceState.waiting(predecessor.getEventId());
                    }
                    continue;
                }
                if (!IBusinessOutboxService.STATUS_PUBLISHED.equals(predecessor.getMqPublishStatus())) {
                    if (IBusinessOutboxService.STATUS_DEAD_LETTER.equals(predecessor.getMqPublishStatus())) {
                        return AggregateSequenceState.blockedByDeadLetter(predecessor.getEventId());
                    }
                    return AggregateSequenceState.waiting(predecessor.getEventId());
                }
                BusinessEventConsumeLog consumeLog = find(predecessor.getEventId(), consumerName);
                if (consumeLog == null || !STATUS_SUCCEEDED.equals(consumeLog.getConsumeStatus())) {
                    if (consumeLog != null && STATUS_DEAD_LETTER.equals(consumeLog.getConsumeStatus())) {
                        return AggregateSequenceState.blockedByDeadLetter(predecessor.getEventId());
                    }
                    return AggregateSequenceState.waiting(predecessor.getEventId());
                }
            }
        }
        if (BusinessEventRouting.INCOME_PROJECTION.equals(consumerName)) {
            return checkProjectionUpstream(event);
        }
        if (BusinessEventRouting.FINANCE_LEDGER.equals(consumerName)) {
            return checkFinanceLedgerUpstream(event);
        }
        return AggregateSequenceState.ready();
    }

    /**
     * 定金、尾款和交付事件会同时创建直推收益与财务台账。两个消费者位于不同队列，
     * 因此财务消费者必须等待本事件的奖励消费者完成，否则首次同步查不到刚创建的收益，
     * 页面只能等后续补偿任务才看到冻结或待结算金额。
     */
    private AggregateSequenceState checkFinanceLedgerUpstream(BusinessEventEnvelope event) {
        if (event == null || !BusinessEventRouting.eventTypes(BusinessEventRouting.FINANCE_LEDGER)
            .contains(event.getEventType())
            || !BusinessEventRouting.eventTypes(BusinessEventRouting.REFERRAL_REWARD).contains(event.getEventType())) {
            return AggregateSequenceState.ready();
        }
        BusinessEventConsumeLog consumeLog = find(event.getEventId(), BusinessEventRouting.REFERRAL_REWARD);
        if (consumeLog == null || !STATUS_SUCCEEDED.equals(consumeLog.getConsumeStatus())) {
            if (consumeLog != null && STATUS_DEAD_LETTER.equals(consumeLog.getConsumeStatus())) {
                return AggregateSequenceState.blockedByDeadLetter(event.getEventId());
            }
            return AggregateSequenceState.waiting(event.getEventId());
        }
        return AggregateSequenceState.ready();
    }

    /**
     * 投影读取的是分佣/财务写入后的结果。它们位于不同队列，必须显式等待当前事件的上游责任域，
     * 但不能等待没有订阅该事件的责任域，否则会把合法事件永久卡住。
     */
    private AggregateSequenceState checkProjectionUpstream(BusinessEventEnvelope event) {
        if (event == null || !BusinessEventRouting.eventTypes(BusinessEventRouting.INCOME_PROJECTION)
            .contains(event.getEventType())) {
            return AggregateSequenceState.ready();
        }
        for (String upstream : List.of(BusinessEventRouting.REFERRAL_REWARD, BusinessEventRouting.FINANCE_LEDGER)) {
            if (!BusinessEventRouting.eventTypes(upstream).contains(event.getEventType())) {
                continue;
            }
            BusinessEventConsumeLog consumeLog = find(event.getEventId(), upstream);
            if (consumeLog == null || !STATUS_SUCCEEDED.equals(consumeLog.getConsumeStatus())) {
                if (consumeLog != null && STATUS_DEAD_LETTER.equals(consumeLog.getConsumeStatus())) {
                    return AggregateSequenceState.blockedByDeadLetter(event.getEventId());
                }
                return AggregateSequenceState.waiting(event.getEventId());
            }
        }
        return AggregateSequenceState.ready();
    }

    public IPage<BusinessEventConsumeLog> pageDeadLetters(Integer pageNum, Integer pageSize) {
        IPage<BusinessEventConsumeLog> page = page(new Page<>(Math.max(1, pageNum == null ? 1 : pageNum), Math.max(1, Math.min(100, pageSize == null ? 20 : pageSize))),
            new LambdaQueryWrapper<BusinessEventConsumeLog>()
                .eq(BusinessEventConsumeLog::getConsumeStatus, STATUS_DEAD_LETTER)
                .orderByAsc(BusinessEventConsumeLog::getDeadLetterTime)
                .orderByAsc(BusinessEventConsumeLog::getId));
        enrichManagementView(page.getRecords());
        return page;
    }

    public IPage<BusinessEventConsumeLog> pageByEventId(String eventId, Integer pageNum, Integer pageSize) {
        IPage<BusinessEventConsumeLog> page = page(new Page<>(Math.max(1, pageNum == null ? 1 : pageNum), Math.max(1, Math.min(100, pageSize == null ? 20 : pageSize))),
            new LambdaQueryWrapper<BusinessEventConsumeLog>()
                .eq(BusinessEventConsumeLog::getEventId, eventId)
                .orderByAsc(BusinessEventConsumeLog::getId));
        enrichManagementView(page.getRecords());
        return page;
    }

    public List<BusinessEventConsumeLog> listDeadLettersByEventId(String eventId) {
        return list(new LambdaQueryWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getEventId, eventId)
            .eq(BusinessEventConsumeLog::getConsumeStatus, STATUS_DEAD_LETTER)
            .orderByAsc(BusinessEventConsumeLog::getId));
    }

    /**
     * 聚合人工重试不能只按请求创建时间投递。只检查当前责任域真正订阅的前序事件，
     * 否则通知等并未订阅的领域事件会错误阻塞财务或收益补偿。
     */
    public boolean hasUnresolvedAggregatePredecessor(BusinessOutbox event, String consumerName) {
        if (event == null || !BusinessEventRouting.requiresAggregateSequence(consumerName)) {
            return false;
        }
        for (BusinessOutbox predecessor : businessOutboxService.listAggregatePredecessors(
            event.getAggregateType(), event.getAggregateId(), event.getAggregateSequence())) {
            if (!BusinessEventRouting.eventTypes(consumerName).contains(predecessor.getEventType())) {
                continue;
            }
            if (!isPredecessorResolved(predecessor, consumerName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 人工重试与正常消费必须使用同一顺序口径。没有消费台账并不等于前序已完成，
     * 它也可能只是消息尚未投递到该责任域；只有 MQ 发布和当前消费者台账都成功，
     * 或 legacy 路径明确成功，才允许放行后序事件。
     */
    private boolean isPredecessorResolved(BusinessOutbox predecessor, String consumerName) {
        boolean mqPath = properties.isMigratedEventType(predecessor.getEventType())
            || BusinessEventRouting.mqRequiredEventTypes().contains(predecessor.getEventType());
        if (mqPath && !IBusinessOutboxService.STATUS_PUBLISHED.equals(predecessor.getMqPublishStatus())) {
            return false;
        }
        if (!mqPath && !IBusinessOutboxService.STATUS_SUCCEEDED.equals(predecessor.getLegacyConsumeStatus())) {
            return false;
        }
        if (!mqPath) {
            return true;
        }
        BusinessEventConsumeLog consumeLog = find(predecessor.getEventId(), consumerName);
        return consumeLog != null && STATUS_SUCCEEDED.equals(consumeLog.getConsumeStatus());
    }

    public BusinessEventConsumeLog getByIdOrNull(Long id) {
        return id == null ? null : getById(id);
    }

    /** 前序检查结果；只暴露状态和被阻塞事件，不允许调用方篡改任何业务事实。 */
    public record AggregateSequenceState(SequenceStatus status, String predecessorEventId) {
        public static AggregateSequenceState ready() { return new AggregateSequenceState(SequenceStatus.READY, null); }
        public static AggregateSequenceState waiting(String eventId) { return new AggregateSequenceState(SequenceStatus.WAITING, eventId); }
        public static AggregateSequenceState blockedByDeadLetter(String eventId) {
            return new AggregateSequenceState(SequenceStatus.BLOCKED_BY_DEAD_LETTER, eventId);
        }
    }

    public enum SequenceStatus {
        READY,
        WAITING,
        BLOCKED_BY_DEAD_LETTER
    }

    private BusinessEventConsumeLog find(String eventId, String consumerName) {
        return getOne(new LambdaQueryWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getEventId, eventId)
            .eq(BusinessEventConsumeLog::getConsumerName, consumerName)
            .last("LIMIT 1"), false);
    }

    /**
     * 运维页面需要将消费台账、不可变 Outbox 与人工重试请求关联展示，但不能允许页面修改其中任何一项。
     * 这里保持查询侧拼装，避免把路由和人工操作字段冗余写回幂等台账。
     */
    private void enrichManagementView(List<BusinessEventConsumeLog> consumeLogs) {
        for (BusinessEventConsumeLog consumeLog : consumeLogs) {
            BusinessOutbox outbox = businessOutboxService.getByEventId(consumeLog.getEventId());
            if (outbox != null) {
                consumeLog.setAggregateType(outbox.getAggregateType());
                consumeLog.setAggregateId(outbox.getAggregateId());
                consumeLog.setAggregateSequence(outbox.getAggregateSequence());
                consumeLog.setEventType(outbox.getEventType());
                consumeLog.setRoutingKey(BusinessEventRouting.routingKey(outbox.getAggregateType(), outbox.getEventType()));
            }
            consumeLog.setQueueName(BusinessEventRouting.queueName(consumeLog.getConsumerName()));
            BusinessEventRetryRequest retryRequest = baseMapper.selectRetryRequest(
                consumeLog.getEventId(), consumeLog.getConsumerName());
            if (retryRequest != null) {
                consumeLog.setRetryRequestStatus(retryRequest.getRetryStatus());
                consumeLog.setRetryRequestedBy(retryRequest.getRequestedBy());
                consumeLog.setRetryRequestedTime(retryRequest.getRequestedTime());
                consumeLog.setRetryPublishedTime(retryRequest.getPublishedTime());
                consumeLog.setRetryRequestLastError(retryRequest.getLastError());
            }
        }
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
