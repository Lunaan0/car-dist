package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.ruoyi.backend.enums.PaymentBizType;
import com.ruoyi.backend.service.IDistFinanceCenterService;
import com.ruoyi.backend.service.StoreRevenueSnapshotService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;

/** 财务台账消费者；失败不会回滚订单通知或收益投影。 */
@Component
@RequiredArgsConstructor
public class FinanceLedgerBusinessEventHandler implements BusinessEventHandler {
    private final IDistFinanceCenterService financeCenterService;
    private final StoreRevenueSnapshotService storeRevenueSnapshotService;
    private final ObjectMapper objectMapper;

    @Override
    public String consumerName() { return BusinessEventRouting.FINANCE_LEDGER; }

    @Override
    public Set<String> supportedEventTypes() { return BusinessEventRouting.eventTypes(consumerName()); }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handle(BusinessEventEnvelope event) {
        JsonNode payload = event.getPayload();
        if (payload == null) {
            payload = objectMapper.createObjectNode();
        }
        if (BusinessEventTypes.PAYMENT_COMPLETED.equals(event.getEventType())
            || BusinessEventTypes.PAYMENT_REFUNDED.equals(event.getEventType())) {
            PaymentBizType bizType = PaymentBizType.fromCode(payload.path("bizType").asText(null));
            long bizId = payload.path("bizId").asLong(event.getAggregateId() == null ? 0L : event.getAggregateId());
            long amountCents = payload.path("amountCents").asLong(0L);
            String occurredText = payload.path("paidTime").asText(null);
            if (occurredText == null || occurredText.isBlank()) {
                occurredText = payload.path("occurredAt").asText(null);
            }
            LocalDateTime occurredAt = occurredText == null || occurredText.isBlank()
                ? event.getOccurredAt() : LocalDateTime.parse(occurredText);
            if (BusinessEventTypes.PAYMENT_COMPLETED.equals(event.getEventType())) {
                storeRevenueSnapshotService.recordPayment(event.getEventId(), bizType, bizId, amountCents, occurredAt);
            } else {
                storeRevenueSnapshotService.rollbackPayment(event.getEventId(), bizType, bizId, amountCents, occurredAt);
            }
        }
        financeCenterService.onBusinessEvent(event.toOutboxSnapshot(objectMapper));
    }
}
