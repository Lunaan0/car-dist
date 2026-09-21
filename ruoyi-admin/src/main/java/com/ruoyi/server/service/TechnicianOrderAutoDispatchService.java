package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.entity.domain.DistServiceTechnician;
import com.ruoyi.server.enums.MaintenanceOrderStatus;
import com.ruoyi.server.enums.RescueOrderStatus;
import com.ruoyi.server.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.server.mapper.DistRescueOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

/**
 * 五分钟无人自主承接后的兜底派单编排。
 *
 * <p>本服务只负责扫描和选择技师，真正的订单写入仍委托给统一订单服务，因而继续复用维保、救援
 * 的条件更新、事件通知和救援技师并发占用校验。自动派单只写入 technician_id，技师仍需确认接单。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TechnicianOrderAutoDispatchService {
    private static final int MAX_BATCH_SIZE = 100;

    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final TechnicianOrderService technicianOrderService;
    private final TechnicianOrderPriorityPolicy priorityPolicy;

    public int dispatchOverdueOrders() {
        LocalDateTime now = LocalDateTime.now();
        Date deadline = Date.from(now.minusMinutes(5).atZone(ZoneId.systemDefault()).toInstant());
        int affected = 0;

        List<DistRescueOrder> rescueOrders = rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getDelFlag, "0")
            .eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.PENDING.getCode())
            .isNull(DistRescueOrder::getTechnicianId)
            .isNotNull(DistRescueOrder::getUserId)
            .and(wrapper -> wrapper.isNull(DistRescueOrder::getCreateTime)
                .or().le(DistRescueOrder::getCreateTime, deadline))
            .orderByAsc(DistRescueOrder::getCreateTime).orderByAsc(DistRescueOrder::getId)
            .last("LIMIT " + MAX_BATCH_SIZE));
        for (DistRescueOrder order : rescueOrders) {
            if (safeDispatchOne(TechnicianOrderEligibilityService.ORDER_RESCUE, order.getId(), order.getUserId(),
                order.getCreateTime(), now)) {
                affected++;
            }
        }

        List<DistMaintenanceOrder> maintenanceOrders = maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getDelFlag, "0")
            .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode())
            .isNull(DistMaintenanceOrder::getTechnicianId)
            .isNotNull(DistMaintenanceOrder::getUserId)
            .and(wrapper -> wrapper.isNull(DistMaintenanceOrder::getCreateTime)
                .or().le(DistMaintenanceOrder::getCreateTime, deadline))
            .orderByAsc(DistMaintenanceOrder::getCreateTime).orderByAsc(DistMaintenanceOrder::getId)
            .last("LIMIT " + MAX_BATCH_SIZE));
        for (DistMaintenanceOrder order : maintenanceOrders) {
            if (safeDispatchOne(TechnicianOrderEligibilityService.ORDER_MAINTENANCE, order.getId(), order.getUserId(),
                order.getCreateTime(), now)) {
                affected++;
            }
        }
        return affected;
    }

    private boolean safeDispatchOne(String type, Long orderId, Long ownerUserId, Date createTime, LocalDateTime now) {
        try {
            return dispatchOne(type, orderId, ownerUserId, createTime, now);
        } catch (RuntimeException exception) {
            // 单个订单的数据库或数据异常不能阻断另一类订单的扫描，下一轮继续重试。
            log.error("自动派单处理订单失败，type={}, orderId={}", type, orderId, exception);
            return false;
        }
    }

    private boolean dispatchOne(String type, Long orderId, Long ownerUserId, Date createTime, LocalDateTime now) {
        if (!priorityPolicy.isAutoDispatchDue(createTime, now)) {
            return false;
        }
        if (createTime == null) {
            log.warn("自动派单订单缺少创建时间，按超时订单处理，type={}, orderId={}", type, orderId);
        }

        List<DistServiceTechnician> candidates;
        try {
            candidates = technicianOrderService.listAssignableTechnicians(type, orderId, ownerUserId);
        } catch (ServiceException exception) {
            log.warn("自动派单跳过资格配置异常，type={}, orderId={}, reason={}", type, orderId, exception.getMessage());
            return false;
        }
        if (candidates.isEmpty()) {
            log.warn("自动派单暂未找到合格技师，type={}, orderId={}", type, orderId);
            return false;
        }

        for (DistServiceTechnician candidate : candidates) {
            try {
                technicianOrderService.assign(type, orderId, candidate.getId());
                log.info("服务订单自动派单成功，type={}, orderId={}, technicianId={}", type, orderId, candidate.getId());
                return true;
            } catch (ServiceException exception) {
                if (!stillWaiting(type, orderId)) {
                    return false;
                }
                // 技师可能在本轮扫描后暂停接单，或救援容量已被其他请求占用；继续尝试下一名候选人。
                log.debug("自动派单候选人不可用，尝试下一名，type={}, orderId={}, technicianId={}, reason={}",
                    type, orderId, candidate.getId(), exception.getMessage());
            }
        }
        log.warn("自动派单候选技师均不可用，订单将在下一轮重试，type={}, orderId={}", type, orderId);
        return false;
    }

    private boolean stillWaiting(String type, Long orderId) {
        if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            DistRescueOrder order = rescueOrderMapper.selectById(orderId);
            return order != null && "0".equals(order.getDelFlag())
                && RescueOrderStatus.PENDING.getCode().equals(order.getOrderStatus())
                && order.getTechnicianId() == null;
        }
        DistMaintenanceOrder order = maintenanceOrderMapper.selectById(orderId);
        return order != null && "0".equals(order.getDelFlag())
            && MaintenanceOrderStatus.WAITING.getCode().equals(order.getOrderStatus())
            && order.getTechnicianId() == null;
    }
}
