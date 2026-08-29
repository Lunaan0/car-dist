package com.ruoyi.backend.mq;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.service.BusinessOutboxService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/** 不同 RabbitMQ 队列之间没有天然顺序，收益投影必须等待本事件实际订阅的上游责任域。 */
class BusinessEventProjectionDependencyTest {

    @Test
    void waitsWhenReferralRewardHasNotCompleted() {
        BusinessEventConsumeLogService service = serviceWithLogs();

        assertEquals(BusinessEventConsumeLogService.SequenceStatus.WAITING,
            service.checkAggregateSequence(projectionEvent("CAR_DEPOSIT_PAID"), BusinessEventRouting.INCOME_PROJECTION).status());
    }

    @Test
    void blocksWhenReferralRewardIsDeadLettered() {
        BusinessEventConsumeLog deadLetter = new BusinessEventConsumeLog();
        deadLetter.setConsumeStatus(BusinessEventConsumeLogService.STATUS_DEAD_LETTER);
        BusinessEventConsumeLogService service = serviceWithLogs(deadLetter);

        assertEquals(BusinessEventConsumeLogService.SequenceStatus.BLOCKED_BY_DEAD_LETTER,
            service.checkAggregateSequence(projectionEvent("CAR_DEPOSIT_PAID"), BusinessEventRouting.INCOME_PROJECTION).status());
    }

    @Test
    void allowsProjectionAfterAllSubscribedUpstreamsSucceed() {
        BusinessEventConsumeLog succeeded = new BusinessEventConsumeLog();
        succeeded.setConsumeStatus(BusinessEventConsumeLogService.STATUS_SUCCEEDED);
        BusinessEventConsumeLogService service = serviceWithLogs(succeeded, succeeded);

        assertEquals(BusinessEventConsumeLogService.SequenceStatus.READY,
            service.checkAggregateSequence(projectionEvent("CAR_DEPOSIT_PAID"), BusinessEventRouting.INCOME_PROJECTION).status());
    }

    @Test
    void doesNotWaitForFinanceWhenFinanceDoesNotSubscribeTheEvent() {
        BusinessEventConsumeLog succeeded = new BusinessEventConsumeLog();
        succeeded.setConsumeStatus(BusinessEventConsumeLogService.STATUS_SUCCEEDED);
        BusinessEventConsumeLogService service = serviceWithLogs(succeeded);

        assertEquals(BusinessEventConsumeLogService.SequenceStatus.READY,
            service.checkAggregateSequence(projectionEvent("STORE_ACCOUNT_ENABLED"), BusinessEventRouting.INCOME_PROJECTION).status());
    }

    private BusinessEventConsumeLogService serviceWithLogs(BusinessEventConsumeLog... logs) {
        BusinessOutboxService outboxService = mock(BusinessOutboxService.class);
        when(outboxService.listAggregatePredecessors(any(), any(), any())).thenReturn(List.of());
        BusinessEventConsumeLogService service = spy(new BusinessEventConsumeLogService(
            mock(BusinessEventConsumeClaimService.class), new DistMqProperties(), outboxService));
        AtomicInteger queryIndex = new AtomicInteger();
        doAnswer(invocation -> logs.length == 0 ? null
            : logs[Math.min(queryIndex.getAndIncrement(), logs.length - 1)])
            .when(service).getOne(any(LambdaQueryWrapper.class), eq(false));
        return service;
    }

    private BusinessEventEnvelope projectionEvent(String eventType) {
        BusinessEventEnvelope event = new BusinessEventEnvelope();
        event.setEventId("projection-" + eventType);
        event.setEventType(eventType);
        event.setAggregateType("car_order");
        event.setAggregateId(100L);
        event.setAggregateSequence(1L);
        return event;
    }
}
