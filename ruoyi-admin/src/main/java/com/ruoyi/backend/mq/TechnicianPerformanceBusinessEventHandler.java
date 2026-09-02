package com.ruoyi.backend.mq;

import com.ruoyi.backend.service.ServiceTechnicianPerformanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/** 技师完成服务后的累计服务量投影消费者。 */
@Component
@RequiredArgsConstructor
public class TechnicianPerformanceBusinessEventHandler implements BusinessEventHandler {

    private final ServiceTechnicianPerformanceService performanceService;

    @Override
    public String consumerName() {
        return BusinessEventRouting.TECHNICIAN_PERFORMANCE;
    }

    @Override
    public Set<String> supportedEventTypes() {
        return BusinessEventRouting.eventTypes(consumerName());
    }

    @Override
    public void handle(BusinessEventEnvelope event) {
        performanceService.refreshFromCompletionEvent(event);
    }
}
