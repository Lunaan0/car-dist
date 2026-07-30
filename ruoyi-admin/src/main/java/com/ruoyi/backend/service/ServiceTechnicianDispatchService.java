package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ServiceTechnicianDispatchService {
    private final IDistServiceTechnicianService technicianService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final TechnicianOrderEligibilityService eligibilityService;
    private final DistAccessoryOrderMapper accessoryOrderMapper;

    public List<DistServiceTechnician> listCandidates(String orderType) { return technicianService.listAssignable(normalizeType(orderType)); }

    public List<DistServiceTechnician> listCandidates(String orderType, Long orderId) {
        String type = normalizeType(orderType);
        java.util.Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
        return technicianService.listAssignable(type).stream()
            .filter(technician -> technicianService.hasApprovedSkills(technician.getId(), requiredSkills)).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void assign(String orderType, Long orderId, Long technicianId) {
        String type = normalizeType(orderType);
        technicianService.requireAssignable(technicianId, type, eligibilityService.resolveRequiredSkills(type, orderId));
        if ("MAINTENANCE".equals(type)) {
            maintenanceOrderService.assignTechnician(orderId, technicianId);
        } else {
            rescueOrderService.assignTechnician(orderId, technicianId);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void accept(Long userId, String orderType, Long orderId) {
        String type = normalizeType(orderType);
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if ("MAINTENANCE".equals(type)) {
            maintenanceOrderService.acceptByTechnician(orderId, technician.getId());
        } else {
            rescueOrderService.acceptByTechnician(orderId, technician.getId(), userId, technician.getName());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void start(Long userId, String orderType, Long orderId) {
        String type = normalizeType(orderType);
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if ("MAINTENANCE".equals(type)) {
            maintenanceOrderService.startByTechnician(orderId, technician.getId());
        } else {
            rescueOrderService.startByTechnician(orderId, technician.getId(), userId, technician.getName());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void complete(Long userId, String orderType, Long orderId) {
        String type = normalizeCompletionType(orderType);
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if ("MAINTENANCE".equals(type)) {
            maintenanceOrderService.completeByTechnician(orderId, technician.getId());
            return;
        }
        if ("ACCESSORY".equals(type)) {
            // 配件订单被技师领取后保持 CHARGING，只有承接技师才能把该状态推进到 COMPLETED。
            // 将归属和状态放在同一次条件更新中，避免重复点击或其他账号越权完成订单。
            if (accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getId, orderId)
                .eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getTechnicianId, technician.getId())
                .eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode())
                .set(DistAccessoryOrder::getOrderStatus, OrderStatus.COMPLETED.getCode())
                .set(DistAccessoryOrder::getCompletedAt, LocalDateTime.now())) != 1) {
                throw new ServiceException("配件订单不可完成、已被处理或不属于当前技师，请刷新后重试");
            }
            return;
        }
        rescueOrderService.completeByTechnician(orderId, technician.getId(), userId, technician.getName());
    }

    private String normalizeType(String type) { String value = type == null ? null : type.trim().toUpperCase(Locale.ROOT); if (!"MAINTENANCE".equals(value) && !"RESCUE".equals(value)) throw new ServiceException("订单类型仅支持 MAINTENANCE 或 RESCUE"); return value; }

    private String normalizeCompletionType(String type) {
        String value = type == null ? null : type.trim().toUpperCase(Locale.ROOT);
        if (!"MAINTENANCE".equals(value) && !"RESCUE".equals(value) && !"ACCESSORY".equals(value)) {
            throw new ServiceException("完成订单类型仅支持 MAINTENANCE、RESCUE 或 ACCESSORY");
        }
        return value;
    }
}
