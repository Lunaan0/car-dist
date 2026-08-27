package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.service.ReferralRewardOrchestrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/** 推荐与代理收益消费者，业务唯一键仍由现有收益表负责最终去重。 */
@Component
@RequiredArgsConstructor
public class ReferralRewardBusinessEventHandler implements BusinessEventHandler {
    private final ReferralRewardOrchestrationService referralRewardOrchestrationService;
    private final ObjectMapper objectMapper;

    @Override
    public String consumerName() { return BusinessEventRouting.REFERRAL_REWARD; }

    @Override
    public Set<String> supportedEventTypes() { return BusinessEventRouting.eventTypes(consumerName()); }

    @Override
    public void handle(BusinessEventEnvelope event) {
        referralRewardOrchestrationService.onBusinessEvent(event.toOutboxSnapshot(objectMapper));
    }
}