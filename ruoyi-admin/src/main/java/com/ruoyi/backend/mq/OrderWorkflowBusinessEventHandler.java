package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.service.OrderDepartmentTaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/** 订单部门待办消费者，和财务、分佣消费者完全独立。 */
@Component
@RequiredArgsConstructor
public class OrderWorkflowBusinessEventHandler implements BusinessEventHandler {
    private final OrderDepartmentTaskService orderDepartmentTaskService;
    private final ObjectMapper objectMapper;

    @Override
    public String consumerName() { return BusinessEventRouting.ORDER_WORKFLOW; }

    @Override
    public Set<String> supportedEventTypes() { return BusinessEventRouting.eventTypes(consumerName()); }

    @Override
    public void handle(BusinessEventEnvelope event) {
        orderDepartmentTaskService.onBusinessEvent(event.toOutboxSnapshot(objectMapper));
    }
}