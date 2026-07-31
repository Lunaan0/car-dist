package com.ruoyi.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.dto.TechnicianOrderCompleteDTO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianCandidateVO;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ServiceTechnicianDispatchService {
    private static final int MAX_COMPLETION_IMAGES = 3;
    private static final String COMPLETION_IMAGE_FOLDER = "technician-service-completion";

    private final IDistServiceTechnicianService technicianService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final TechnicianOrderEligibilityService eligibilityService;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final ObjectMapper objectMapper;

    public List<ServiceTechnicianCandidateVO> listCandidates(String orderType) {
        return toCandidateVOs(technicianService.listAssignable(normalizeType(orderType)));
    }

    public List<ServiceTechnicianCandidateVO> listCandidates(String orderType, Long orderId) {
        String type = normalizeType(orderType);
        java.util.Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
        return toCandidateVOs(technicianService.listAssignable(type).stream()
            .filter(technician -> technicianService.hasApprovedSkills(technician.getId(), requiredSkills)).toList());
    }

    private List<ServiceTechnicianCandidateVO> toCandidateVOs(List<DistServiceTechnician> technicians) {
        return technicians.stream()
            .map(item -> new ServiceTechnicianCandidateVO(item.getId(), item.getName(), item.getPhone()))
            .toList();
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
        complete(userId, orderType, orderId, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void complete(Long userId, String orderType, Long orderId, TechnicianOrderCompleteDTO completion) {
        String type = normalizeCompletionType(orderType);
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        CompletionEvidence evidence = normalizeCompletionEvidence(userId, completion);
        if ("MAINTENANCE".equals(type)) {
            maintenanceOrderService.completeByTechnician(orderId, technician.getId(),
                evidence.images(), evidence.remark());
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
                .set(DistAccessoryOrder::getCompletedAt, LocalDateTime.now())
                .set(DistAccessoryOrder::getCompletionImages, evidence.images())
                .set(DistAccessoryOrder::getCompletionRemark, evidence.remark())) != 1) {
                throw new ServiceException("配件订单不可完成、已被处理或不属于当前技师，请刷新后重试");
            }
            return;
        }
        rescueOrderService.completeByTechnician(orderId, technician.getId(), userId, technician.getName(),
            evidence.images(), evidence.remark());
    }

    /**
     * 完工图片由通用上传接口按当前技师账号归档。完成订单时再次校验对象键前缀，
     * 防止客户端伪造其他账号的公开图片键写入与本人无关的订单。
     */
    private CompletionEvidence normalizeCompletionEvidence(Long userId, TechnicianOrderCompleteDTO completion) {
        List<String> sourceImages = completion == null || completion.getCompletionImages() == null
            ? List.of() : completion.getCompletionImages();
        if (sourceImages.size() > MAX_COMPLETION_IMAGES) {
            throw new ServiceException("完工图片最多上传 3 张");
        }

        String expectedPrefix = COMPLETION_IMAGE_FOLDER + "/" + userId + "/";
        Set<String> uniqueImages = new LinkedHashSet<>();
        for (String sourceImage : sourceImages) {
            String objectKey = sourceImage == null ? "" : sourceImage.trim();
            if (objectKey.isEmpty()) {
                throw new ServiceException("完工图片不能为空");
            }
            if (!objectKey.startsWith(expectedPrefix)) {
                throw new ServiceException("完工图片不属于当前技师");
            }
            if (!uniqueImages.add(objectKey)) {
                throw new ServiceException("完工图片不能重复");
            }
        }

        String remark = completion == null || completion.getCompletionRemark() == null
            ? null : completion.getCompletionRemark().trim();
        if (remark != null && remark.isEmpty()) {
            remark = null;
        }
        if (remark != null && remark.length() > 500) {
            throw new ServiceException("完工备注不能超过 500 个字符");
        }
        if (uniqueImages.isEmpty()) {
            return new CompletionEvidence(null, remark);
        }
        try {
            return new CompletionEvidence(objectMapper.writeValueAsString(new ArrayList<>(uniqueImages)), remark);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("完工图片保存失败");
        }
    }

    private record CompletionEvidence(String images, String remark) {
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
