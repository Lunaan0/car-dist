package com.ruoyi.backend.mq;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 消费处理租约的独立事务服务。
 *
 * <p>租约必须先于真正的业务处理提交。这样两个应用实例同时收到相同事件时，只有一个实例可以进入
 * Handler；另一个实例不会因重复消费而执行同一笔财务、收益或通知副作用。</p>
 */
@Service
@RequiredArgsConstructor
public class BusinessEventConsumeClaimService {
    private final BusinessEventConsumeLogMapper consumeLogMapper;
    private final DistMqProperties properties;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ConsumeClaimResult tryClaim(BusinessEventEnvelope event, String consumerName, String messageId) {
        return tryClaim(event, consumerName, messageId, false);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ConsumeClaimResult tryClaim(BusinessEventEnvelope event, String consumerName, String messageId,
                                       boolean manualRetry) {
        LocalDateTime now = LocalDateTime.now();
        BusinessEventConsumeLog existing = find(event.getEventId(), consumerName);
        if (existing == null) {
            BusinessEventConsumeLog created = new BusinessEventConsumeLog();
            created.setEventId(event.getEventId());
            created.setConsumerName(consumerName);
            created.setConsumeStatus(BusinessEventConsumeLogService.STATUS_PROCESSING);
            created.setMessageId(messageId);
            created.setRetryCount(0);
            String claimToken = UUID.randomUUID().toString();
            created.setClaimToken(claimToken);
            created.setClaimUntil(now.plusNanos(properties.getConsumerClaimLeaseMs() * 1_000_000L));
            created.setCreateTime(now);
            created.setUpdatedTime(now);
            try {
                consumeLogMapper.insert(created);
                return ConsumeClaimResult.claimed(claimToken);
            } catch (DuplicateKeyException ignored) {
                // 唯一键 (event_id, consumer_name) 是多实例竞争的最终仲裁；重新读取后按既有状态处理。
                existing = find(event.getEventId(), consumerName);
                if (existing == null) {
                    throw ignored;
                }
            }
        }
        if (BusinessEventConsumeLogService.STATUS_SUCCEEDED.equals(existing.getConsumeStatus())) {
            return ConsumeClaimResult.of(ConsumeDecision.ALREADY_SUCCEEDED);
        }
        if (BusinessEventConsumeLogService.STATUS_DEAD_LETTER.equals(existing.getConsumeStatus()) && !manualRetry) {
            return ConsumeClaimResult.of(ConsumeDecision.ALREADY_DEAD_LETTERED);
        }
        if (BusinessEventConsumeLogService.STATUS_PROCESSING.equals(existing.getConsumeStatus())
            && existing.getClaimUntil() != null && existing.getClaimUntil().isAfter(now)) {
            return ConsumeClaimResult.of(ConsumeDecision.IN_PROGRESS);
        }
        String claimToken = UUID.randomUUID().toString();
        // 只有人工重试消息已实际到达且原状态仍为最终死信时才开始新的自动重试周期。
        // 不能在管理 HTTP 或 Dispatcher 发布前复位，否则进程在投递前退出会形成不可见的消息丢失窗口。
        boolean reopenDeadLetter = manualRetry
            && BusinessEventConsumeLogService.STATUS_DEAD_LETTER.equals(existing.getConsumeStatus());
        LambdaUpdateWrapper<BusinessEventConsumeLog> reclaim = new LambdaUpdateWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getId, existing.getId())
            .ne(BusinessEventConsumeLog::getConsumeStatus, BusinessEventConsumeLogService.STATUS_SUCCEEDED)
            .and(wrapper -> wrapper.ne(BusinessEventConsumeLog::getConsumeStatus, BusinessEventConsumeLogService.STATUS_PROCESSING)
                .or()
                .isNull(BusinessEventConsumeLog::getClaimUntil)
                .or()
                .le(BusinessEventConsumeLog::getClaimUntil, now))
            .set(BusinessEventConsumeLog::getConsumeStatus, BusinessEventConsumeLogService.STATUS_PROCESSING)
            .set(BusinessEventConsumeLog::getMessageId, messageId)
            .set(BusinessEventConsumeLog::getClaimToken, claimToken)
            .set(BusinessEventConsumeLog::getClaimUntil, now.plusNanos(properties.getConsumerClaimLeaseMs() * 1_000_000L))
            .set(reopenDeadLetter, BusinessEventConsumeLog::getRetryCount, 0)
            .set(reopenDeadLetter, BusinessEventConsumeLog::getDeadLetterTime, null)
            .set(reopenDeadLetter, BusinessEventConsumeLog::getLastError, null)
            .set(reopenDeadLetter, BusinessEventConsumeLog::getErrorMessage, null)
            .set(reopenDeadLetter, BusinessEventConsumeLog::getNextRetryTime, null)
            .set(BusinessEventConsumeLog::getUpdatedTime, now);
        if (!manualRetry) {
            reclaim.ne(BusinessEventConsumeLog::getConsumeStatus, BusinessEventConsumeLogService.STATUS_DEAD_LETTER);
        }
        int affected = consumeLogMapper.update(null, reclaim);
        return affected > 0 ? ConsumeClaimResult.claimed(claimToken) : ConsumeClaimResult.of(ConsumeDecision.IN_PROGRESS);
    }

    private BusinessEventConsumeLog find(String eventId, String consumerName) {
        return consumeLogMapper.selectOne(new LambdaQueryWrapper<BusinessEventConsumeLog>()
            .eq(BusinessEventConsumeLog::getEventId, eventId)
            .eq(BusinessEventConsumeLog::getConsumerName, consumerName)
            .last("LIMIT 1"));
    }

    public enum ConsumeDecision {
        CLAIMED,
        ALREADY_SUCCEEDED,
        ALREADY_DEAD_LETTERED,
        IN_PROGRESS
    }

    /** 令牌只在本次成功认领时返回；后续状态更新必须携带这个值。 */
    public record ConsumeClaimResult(ConsumeDecision decision, String claimToken) {
        static ConsumeClaimResult claimed(String token) { return new ConsumeClaimResult(ConsumeDecision.CLAIMED, token); }
        static ConsumeClaimResult of(ConsumeDecision decision) { return new ConsumeClaimResult(decision, null); }
    }
}
