package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ServiceTechnicianDispatchService {
    private final IDistServiceTechnicianService technicianService;
    private final IDistUserService distUserService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final TechnicianOrderEligibilityService eligibilityService;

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
        DistServiceTechnician technician = technicianService.requireAssignable(technicianId, type,
            eligibilityService.resolveRequiredSkills(type, orderId));
        DistUser technicianUser = technician.getUserId() == null ? null : distUserService.getById(technician.getUserId());
        if (technicianUser == null || technicianUser.getStoreId() == null || Boolean.TRUE.equals(technicianUser.getStatus())) {
            throw new ServiceException("派单技师未绑定有效门店");
        }
        if ("MAINTENANCE".equals(type)) {
            maintenanceOrderService.assignTechnician(orderId, technicianId, technicianUser.getStoreId());
        } else {
            rescueOrderService.assignTechnician(orderId, technicianId, technicianUser.getStoreId());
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
        String type = normalizeType(orderType);
        if ("MAINTENANCE".equals(type)) {
            throw new ServiceException("维保完工需由售后入口同时回写车辆里程");
        }
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        rescueOrderService.completeByTechnician(orderId, technician.getId(), userId, technician.getName());
    }

    private String normalizeType(String type) { String value = type == null ? null : type.trim().toUpperCase(Locale.ROOT); if (!"MAINTENANCE".equals(value) && !"RESCUE".equals(value)) throw new ServiceException("订单类型仅支持 MAINTENANCE 或 RESCUE"); return value; }
}
