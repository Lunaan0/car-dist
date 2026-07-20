package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.IDistServiceTechnicianService;
import com.ruoyi.backend.service.ServiceTechnicianDispatchService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ServiceTechnicianDispatchServiceImpl implements ServiceTechnicianDispatchService {
    private final IDistServiceTechnicianService technicianService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;

    @Override
    public List<DistServiceTechnician> listCandidates(String orderType) { return technicianService.listAssignable(normalizeType(orderType)); }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assign(String orderType, Long orderId, Long technicianId) {
        String type = normalizeType(orderType);
        if ("MAINTENANCE".equals(type)) {
            DistMaintenanceOrder order = requireMaintenanceOrder(orderId);
            assertDispatchable(order.getOrderStatus());
            technicianService.requireAssignable(technicianId, type);
            if (!maintenanceOrderService.update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getId, order.getId())
                .eq(DistMaintenanceOrder::getOrderStatus, "0")
                .set(DistMaintenanceOrder::getTechnicianId, technicianId))) {
                throw new ServiceException("维保订单状态已变化，请刷新后重试");
            }
        } else {
            DistRescueOrder order = requireRescueOrder(orderId);
            assertDispatchable(order.getOrderStatus());
            technicianService.requireAssignable(technicianId, type);
            if (!rescueOrderService.update(new LambdaUpdateWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getId, order.getId())
                .eq(DistRescueOrder::getOrderStatus, "0")
                .set(DistRescueOrder::getTechnicianId, technicianId))) {
                throw new ServiceException("救援订单状态已变化，请刷新后重试");
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void accept(Long userId, String orderType, Long orderId) {
        String type = normalizeType(orderType);
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if ("MAINTENANCE".equals(type)) {
            DistMaintenanceOrder order = requireMaintenanceOrder(orderId);
            assertAssignedTo(order.getTechnicianId(), technician.getId());
            if (!"0".equals(order.getOrderStatus())) throw new ServiceException("当前维保订单无法接单");
            if (!maintenanceOrderService.update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getId, order.getId())
                .eq(DistMaintenanceOrder::getTechnicianId, technician.getId())
                .eq(DistMaintenanceOrder::getOrderStatus, "0")
                .set(DistMaintenanceOrder::getOrderStatus, "1"))) {
                throw new ServiceException("维保订单已被改派或状态已变化，请刷新后重试");
            }
        } else {
            DistRescueOrder order = requireRescueOrder(orderId);
            assertAssignedTo(order.getTechnicianId(), technician.getId());
            if (!"0".equals(order.getOrderStatus())) throw new ServiceException("当前救援订单无法接单");
            if (!rescueOrderService.update(new LambdaUpdateWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getId, order.getId())
                .eq(DistRescueOrder::getTechnicianId, technician.getId())
                .eq(DistRescueOrder::getOrderStatus, "0")
                .set(DistRescueOrder::getOrderStatus, "1"))) {
                throw new ServiceException("救援订单已被改派或状态已变化，请刷新后重试");
            }
        }
    }

    private DistMaintenanceOrder requireMaintenanceOrder(Long id) { DistMaintenanceOrder order = maintenanceOrderService.getById(id); if (order == null || !"0".equals(order.getDelFlag())) throw new ServiceException("维保订单不存在"); return order; }
    private DistRescueOrder requireRescueOrder(Long id) { DistRescueOrder order = rescueOrderService.getById(id); if (order == null || !"0".equals(order.getDelFlag())) throw new ServiceException("救援订单不存在"); return order; }
    private void assertDispatchable(String status) { if (!"0".equals(status)) throw new ServiceException("仅待接单订单可以派单或改派"); }
    private void assertAssignedTo(Long assignedId, Long technicianId) { if (assignedId == null || !assignedId.equals(technicianId)) throw new ServiceException("该订单未指派给当前技师"); }
    private String normalizeType(String type) { String value = type == null ? null : type.trim().toUpperCase(Locale.ROOT); if (!"MAINTENANCE".equals(value) && !"RESCUE".equals(value)) throw new ServiceException("订单类型仅支持 MAINTENANCE 或 RESCUE"); return value; }
}
