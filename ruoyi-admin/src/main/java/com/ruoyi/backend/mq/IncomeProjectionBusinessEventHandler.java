package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.service.ReferralIncomeProjectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/** 首页、代理和门店收益投影消费者。 */
@Component
@RequiredArgsConstructor
public class IncomeProjectionBusinessEventHandler implements BusinessEventHandler {
    private final ReferralIncomeProjectionService referralIncomeProjectionService;
    private final ObjectMapper objectMapper;

    @Override
    public String consumerName() { return BusinessEventRouting.INCOME_PROJECTION; }

    @Override
    public Set<String> supportedEventTypes() { return BusinessEventRouting.eventTypes(consumerName()); }

    @Override
    public void handle(BusinessEventEnvelope event) {
        referralIncomeProjectionService.rebuildAffected(event.toOutboxSnapshot(objectMapper));
    }
}