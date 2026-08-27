package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.service.IDistFinanceCenterService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/** 财务台账消费者；失败不会回滚订单通知或收益投影。 */
@Component
@RequiredArgsConstructor
public class FinanceLedgerBusinessEventHandler implements BusinessEventHandler {
    private final IDistFinanceCenterService financeCenterService;
    private final ObjectMapper objectMapper;

    @Override
    public String consumerName() { return BusinessEventRouting.FINANCE_LEDGER; }

    @Override
    public Set<String> supportedEventTypes() { return BusinessEventRouting.eventTypes(consumerName()); }

    @Override
    public void handle(BusinessEventEnvelope event) {
        financeCenterService.onBusinessEvent(event.toOutboxSnapshot(objectMapper));
    }
}