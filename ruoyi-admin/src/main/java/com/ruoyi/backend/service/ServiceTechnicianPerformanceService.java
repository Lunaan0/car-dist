package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistServiceTechnicianRatingLog;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianServiceCountLogVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianServiceCountVO;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianRatingLogMapper;
import com.ruoyi.backend.mq.BusinessEventEnvelope;
import com.ruoyi.backend.mq.BusinessEventRouting;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import org.springframework.beans.BeanUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.math.BigDecimal;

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
    private final DistServiceTechnicianRatingLogMapper serviceCountLogMapper;
    private final ObjectMapper objectMapper;

    /** 后台设置累计服务数；真实完成订单数继续作为事实基数参与后续增量。 */
    @Transactional(rollbackFor = Exception.class)
    public ServiceTechnicianServiceCountVO adjustServiceCount(Long technicianId, Integer requestedCount, String reason) {
        if (technicianId == null) {
            throw new ServiceException("技师不存在或已删除");
        }
        if (requestedCount == null || requestedCount < 0) {
            throw new ServiceException("累计服务数不能小于 0");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (normalizedReason == null || normalizedReason.isEmpty()) {
            throw new ServiceException("调整原因不能为空");
        }
        if (normalizedReason.length() > 500) {
            throw new ServiceException("调整原因不能超过 500 个字符");
        }
        DistServiceTechnician technician = technicianMapper.selectForServiceCountUpdate(technicianId);
        if (technician == null) {
            throw new ServiceException("技师不存在或已删除");
        }
        int completedFactCount = safeCount(technicianMapper.selectCompletedServiceCount(technicianId));
        int beforeOffset = technician.getServiceCountAdjustmentOffset() == null
            ? 0 : technician.getServiceCountAdjustmentOffset();
        int beforeCount = displayCount(beforeOffset, completedFactCount);
        long offsetLong = (long) requestedCount - completedFactCount;
        if (offsetLong < Integer.MIN_VALUE || offsetLong > Integer.MAX_VALUE) {
            throw new ServiceException("累计服务数超出可调整范围");
        }
        int afterOffset = (int) offsetLong;
        technician.setServiceCountAdjustmentOffset(afterOffset).setServiceCount(requestedCount);
        if (technicianMapper.updateById(technician) != 1) {
            throw new ServiceException("更新技师服务量失败，请稍后重试");
        }
        LocalDateTime now = LocalDateTime.now();
        DistServiceTechnicianRatingLog log = new DistServiceTechnicianRatingLog()
            .setTechnicianId(technicianId)
            .setAdjustmentType("SERVICE_COUNT")
            .setBeforeRating(BigDecimal.ZERO)
            .setAfterRating(BigDecimal.ZERO)
            .setBeforeWeightCount(0)
            .setAfterWeightCount(0)
            .setBeforeServiceCount(beforeCount)
            .setAfterServiceCount(requestedCount)
            .setCompletedFactCount(completedFactCount)
            .setBeforeAdjustmentOffset(beforeOffset)
            .setAfterAdjustmentOffset(afterOffset)
            .setReason(normalizedReason)
            .setOperatorId(SecurityUtils.getUserId())
            .setOperatorName(SecurityUtils.getUsername())
            .setCreateTime(now);
        serviceCountLogMapper.insert(log);
        ServiceTechnicianServiceCountVO result = new ServiceTechnicianServiceCountVO();
        result.setServiceCount(requestedCount);
        result.setCompletedFactCount(completedFactCount);
        result.setAdjustmentOffset(afterOffset);
        result.setAdjustmentTime(now);
        return result;
    }

    public IPage<DistServiceTechnicianServiceCountLogVO> listServiceCountLogs(Long technicianId, Integer pageNum, Integer pageSize) {
        if (technicianId == null || technicianMapper.selectById(technicianId) == null) {
            throw new ServiceException("技师不存在或已删除");
        }
        long normalizedPageNum = Math.max(pageNum == null ? 1 : pageNum, 1);
        long normalizedPageSize = Math.min(Math.max(pageSize == null ? 10 : pageSize, 1), 100);
        return serviceCountLogMapper.selectPage(new Page<DistServiceTechnicianRatingLog>(normalizedPageNum, normalizedPageSize),
            new LambdaQueryWrapper<DistServiceTechnicianRatingLog>()
                .eq(DistServiceTechnicianRatingLog::getTechnicianId, technicianId)
                .eq(DistServiceTechnicianRatingLog::getAdjustmentType, "SERVICE_COUNT")
                .orderByDesc(DistServiceTechnicianRatingLog::getId))
            .convert(this::toServiceCountLogVO);
    }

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

    private int safeCount(Integer count) {
        return count == null ? 0 : Math.max(count, 0);
    }

    private int displayCount(int offset, int completedFactCount) {
        long value = (long) offset + completedFactCount;
        return (int) Math.max(0L, Math.min(value, Integer.MAX_VALUE));
    }

    private DistServiceTechnicianServiceCountLogVO toServiceCountLogVO(DistServiceTechnicianRatingLog log) {
        DistServiceTechnicianServiceCountLogVO vo = new DistServiceTechnicianServiceCountLogVO();
        BeanUtils.copyProperties(log, vo);
        return vo;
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
