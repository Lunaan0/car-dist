package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mq.BusinessEventEnvelope;
import com.ruoyi.backend.mq.BusinessEventRouting;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 技师累计服务量投影维护。
 *
 * <p>完成事件可能被 RabbitMQ 或旧 Outbox 链路重复投递，因此这里不执行盲目自增，
 * 而是按三类订单的已完成事实重算档案计数。这样重复消费、消费重试和 MQ 灰度切换
 * 都只会得到同一个结果；页面的实时聚合仍是最终展示来源。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ServiceTechnicianPerformanceService {

    private final DistServiceTechnicianMapper technicianMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final ObjectMapper objectMapper;

    /** 处理 MQ 消息中的技师服务完成事件。 */
    @Transactional(rollbackFor = Exception.class)
    public void refreshFromCompletionEvent(BusinessEventEnvelope event) {
        if (event == null || !BusinessEventRouting.technicianPerformanceEventTypes()
            .contains(event.getEventType())) {
            throw new IllegalArgumentException("不是技师服务完成事件");
        }
        Long technicianId = event.getPayload() == null ? null
            : event.getPayload().path("technicianId").isNumber()
                ? event.getPayload().path("technicianId").asLong() : null;
        if (technicianId == null) {
            technicianId = findTechnicianId(event.getAggregateType(), event.getAggregateId());
        }
        if (technicianId == null) {
            // 历史脏订单可能没有技师归属，完成事实仍应保留，但不能写入任意技师档案。
            log.warn("技师服务完成事件缺少技师归属，跳过计数维护，eventId={}, aggregateType={}, aggregateId={}",
                event.getEventId(), event.getAggregateType(), event.getAggregateId());
            return;
        }
        // 按事实重算而非累加，天然兼容至少一次投递和旧链路/MQ 切换期间的重复处理。
        if (technicianMapper.refreshServiceCounts(technicianId) == 0) {
            log.warn("技师档案不存在或已删除，跳过服务计数维护，technicianId={}, eventId={}",
                technicianId, event.getEventId());
        }
    }

    /** 旧 Outbox 轮询链路复用与 MQ 完全相同的计数逻辑。 */
    @Transactional(rollbackFor = Exception.class)
    public void refreshFromCompletionOutbox(BusinessOutbox event) {
        refreshFromCompletionEvent(BusinessEventEnvelope.fromOutbox(event, objectMapper));
    }

    private Long findTechnicianId(String aggregateType, Long aggregateId) {
        if (aggregateId == null || aggregateType == null) {
            return null;
        }
        return switch (aggregateType) {
            case "maintenance_order" -> {
                DistMaintenanceOrder order = maintenanceOrderMapper.selectById(aggregateId);
                yield order == null ? null : order.getTechnicianId();
            }
            case "rescue_order" -> {
                DistRescueOrder order = rescueOrderMapper.selectById(aggregateId);
                yield order == null ? null : order.getTechnicianId();
            }
            case "accessory_order" -> {
                DistAccessoryOrder order = accessoryOrderMapper.selectById(aggregateId);
                yield order == null ? null : order.getTechnicianId();
            }
            default -> null;
        };
    }
}
