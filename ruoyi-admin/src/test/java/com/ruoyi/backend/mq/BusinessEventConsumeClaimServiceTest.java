package com.ruoyi.backend.mq;

import com.ruoyi.backend.service.BusinessOutboxService;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 手工重试只能在消息已经到达消费者后重开死信，且应开始新的有限重试周期。 */
class BusinessEventConsumeClaimServiceTest {

    @Test
    void manualRetryResetsCounterOnlyWhenReclaimingDeadLetter() throws Exception {
        String source = Files.readString(Path.of("..", "ruoyi-admin", "src", "main", "java", "com", "ruoyi",
            "backend", "mq", "BusinessEventConsumeClaimService.java"));

        assertTrue(source.contains("boolean reopenDeadLetter = manualRetry"));
        assertTrue(source.contains(".set(reopenDeadLetter, BusinessEventConsumeLog::getRetryCount, 0)"));
        assertTrue(source.contains(".set(reopenDeadLetter, BusinessEventConsumeLog::getDeadLetterTime, null)"));
    }

    /**
     * Handler 在取得消费租约后发现外部归档租约仍有效时，只能延后当前消息。若被包装为普通失败，
     * 会错误消耗重试次数并长时间持有 processing 租约。
     */
    @Test
    void claimedHandlerDeferralPreservesClaimTokenWithoutRecordingOrdinaryFailure() throws Exception {
        BusinessEventConsumeClaimService claimService = mock(BusinessEventConsumeClaimService.class);
        BusinessOutboxService outboxService = mock(BusinessOutboxService.class);
        BusinessEventConsumeLogService consumeLogService = spy(new BusinessEventConsumeLogService(
            claimService, new DistMqProperties(), outboxService));
        BusinessEventEnvelope event = new BusinessEventEnvelope();
        event.setEventId("event-claim-deferral");
        event.setEventType("CONTRACT_ARCHIVE_REQUESTED");
        BusinessEventHandler handler = new BusinessEventHandler() {
            @Override
            public String consumerName() {
                return BusinessEventRouting.CONTRACT_INTEGRATION;
            }

            @Override
            public Set<String> supportedEventTypes() {
                return Set.of("CONTRACT_ARCHIVE_REQUESTED");
            }

            @Override
            public void handle(BusinessEventEnvelope ignored) {
                throw new BusinessEventProcessingException("event-claim-deferral", consumerName());
            }
        };
        when(claimService.tryClaim(event, handler.consumerName(), "message-claim-deferral", false))
            .thenReturn(BusinessEventConsumeClaimService.ConsumeClaimResult.claimed("claim-token"));

        BusinessEventClaimedProcessingException exception = assertThrows(
            BusinessEventClaimedProcessingException.class,
            () -> consumeLogService.consumeOnce(event, handler, "message-claim-deferral", false));

        assertEquals("claim-token", exception.getClaimToken());
        assertTrue(exception.getCause() instanceof BusinessEventProcessingException);
        verify(consumeLogService, org.mockito.Mockito.never()).update(any());
    }
}
