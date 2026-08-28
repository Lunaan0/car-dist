package com.ruoyi.backend.mq;

import com.ruoyi.backend.service.VehicleMaintenancePlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/** 交付后的非核心维保计划创建消费者。 */
@Component
@RequiredArgsConstructor
public class AfterSaleMaintenanceBusinessEventHandler implements BusinessEventHandler {
    private final VehicleMaintenancePlanService vehicleMaintenancePlanService;

    @Override
    public String consumerName() { return BusinessEventRouting.AFTERSALE_MAINTENANCE; }

    @Override
    public Set<String> supportedEventTypes() { return BusinessEventRouting.eventTypes(consumerName()); }

    @Override
    public void handle(BusinessEventEnvelope event) {
        if (event.getAggregateId() == null) {
            throw new IllegalArgumentException("交付事件缺少订单聚合编号");
        }
        vehicleMaintenancePlanService.ensurePlanForDeliveredOrder(event.getAggregateId());
    }
}