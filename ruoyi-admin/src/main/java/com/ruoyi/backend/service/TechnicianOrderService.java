package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.TechnicianOrderQueryDTO;
import com.ruoyi.backend.entity.vo.TechnicianOrderVO;
import com.ruoyi.backend.enums.MaintenanceOrderStatus;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.RescueOrderStatus;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 技师自主接单及完成订单查询。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TechnicianOrderService {
    private final IDistServiceTechnicianService technicianService;
    private final IDistUserService distUserService;
    private final TechnicianOrderEligibilityService eligibilityService;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;

    public IPage<TechnicianOrderVO> listAvailable(Long userId, TechnicianOrderQueryDTO query) {
        DistServiceTechnician technician = requireAvailableTechnician(userId);
        List<TechnicianOrderVO> records = new ArrayList<>();
        rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getDelFlag, "0").eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.PENDING.getCode())
                .isNull(DistRescueOrder::getTechnicianId).orderByAsc(DistRescueOrder::getCreateTime))
            .forEach(order -> appendIfQualified(records, technician, TechnicianOrderEligibilityService.ORDER_RESCUE, order.getId(), () -> rescueVo(order)));
        maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getDelFlag, "0").eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode())
                .isNull(DistMaintenanceOrder::getTechnicianId).orderByAsc(DistMaintenanceOrder::getAppointmentDate).orderByAsc(DistMaintenanceOrder::getAppointmentTime))
            .forEach(order -> appendIfQualified(records, technician, TechnicianOrderEligibilityService.ORDER_MAINTENANCE, order.getId(), () -> maintenanceVo(order)));
        // 配件配送和到店安装没有指定技能门槛；已审核且空闲的技师均可承接。
        accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getDelFlag, "0").eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode())
                .isNull(DistAccessoryOrder::getTechnicianId).orderByAsc(DistAccessoryOrder::getPaidAt))
            .forEach(order -> records.add(accessoryVo(order)));
        records.sort(Comparator.comparing(TechnicianOrderVO::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())));
        return page(records, query);
    }

    @Transactional(rollbackFor = Exception.class)
    public void claim(Long userId, String orderType, Long orderId) {
        DistServiceTechnician technician = requireAvailableTechnician(userId);
        String type = eligibilityService.normalizeOrderType(orderType);
        DistUser user = distUserService.getById(technician.getUserId());
        if (user == null || user.getStoreId() == null || Boolean.TRUE.equals(user.getStatus())) {
            throw new ServiceException("技师未绑定有效门店，不能接单");
        }
        Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
        if (!TechnicianOrderEligibilityService.ORDER_ACCESSORY.equals(type)) {
            technicianService.requireAssignable(technician.getId(), type, requiredSkills);
        }
        int rows;
        if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            rows = rescueOrderMapper.update(null, new LambdaUpdateWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getId, orderId).eq(DistRescueOrder::getDelFlag, "0")
                .eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.PENDING.getCode()).isNull(DistRescueOrder::getTechnicianId)
                .set(DistRescueOrder::getTechnicianId, technician.getId()).set(DistRescueOrder::getStoreId, user.getStoreId()));
        } else if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            rows = maintenanceOrderMapper.update(null, new LambdaUpdateWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getId, orderId).eq(DistMaintenanceOrder::getDelFlag, "0")
                .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode()).isNull(DistMaintenanceOrder::getTechnicianId)
                .set(DistMaintenanceOrder::getTechnicianId, technician.getId()).set(DistMaintenanceOrder::getStoreId, user.getStoreId()));
        } else {
            rows = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getId, orderId).eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode()).isNull(DistAccessoryOrder::getTechnicianId)
                .set(DistAccessoryOrder::getTechnicianId, technician.getId()));
        }
        if (rows != 1) {
            throw new ServiceException("订单已被其他技师承接或状态已变化，请刷新后重试");
        }
    }

    public IPage<TechnicianOrderVO> listCompleted(Long userId, TechnicianOrderQueryDTO query) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        List<TechnicianOrderVO> records = new ArrayList<>();
        rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>().eq(DistRescueOrder::getDelFlag, "0")
                .eq(DistRescueOrder::getTechnicianId, technician.getId()).eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.COMPLETED.getCode()))
            .forEach(order -> records.add(rescueVo(order)));
        maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>().eq(DistMaintenanceOrder::getDelFlag, "0")
                .eq(DistMaintenanceOrder::getTechnicianId, technician.getId()).eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.COMPLETED.getCode()))
            .forEach(order -> records.add(maintenanceVo(order)));
        accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>().eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getTechnicianId, technician.getId()).eq(DistAccessoryOrder::getOrderStatus, OrderStatus.COMPLETED.getCode()))
            .forEach(order -> records.add(accessoryVo(order)));
        records.sort(Comparator.comparing(TechnicianOrderVO::getCompletedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return page(records, query);
    }

    /**
     * Available orders disappear after a successful claim.  Return the
     * technician's non-final orders separately so the App can continue the
     * confirmation and fulfilment workflow after a refresh.
     */
    public IPage<TechnicianOrderVO> listActive(Long userId, TechnicianOrderQueryDTO query) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        List<TechnicianOrderVO> records = new ArrayList<>();
        rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>().eq(DistRescueOrder::getDelFlag, "0")
                .eq(DistRescueOrder::getTechnicianId, technician.getId())
                .notIn(DistRescueOrder::getOrderStatus, RescueOrderStatus.COMPLETED.getCode(), RescueOrderStatus.CANCELLED.getCode()))
            .forEach(order -> records.add(rescueVo(order)));
        maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>().eq(DistMaintenanceOrder::getDelFlag, "0")
                .eq(DistMaintenanceOrder::getTechnicianId, technician.getId())
                .notIn(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.COMPLETED.getCode(), MaintenanceOrderStatus.CANCELLED.getCode()))
            .forEach(order -> records.add(maintenanceVo(order)));
        accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>().eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getTechnicianId, technician.getId())
                .eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode()))
            .forEach(order -> records.add(accessoryVo(order)));
        records.sort(Comparator.comparing(TechnicianOrderVO::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())));
        return page(records, query);
    }

    private void appendIfQualified(List<TechnicianOrderVO> records, DistServiceTechnician technician, String type, Long orderId,
                                   java.util.function.Supplier<TechnicianOrderVO> supplier) {
        try {
            Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
            if (technicianService.hasApprovedSkills(technician.getId(), requiredSkills)) {
                TechnicianOrderVO order = supplier.get();
                order.setRequiredSkillCodes(new ArrayList<>(requiredSkills));
                records.add(order);
            }
        } catch (ServiceException exception) {
            // Keep the incomplete order out of the claim queue, but make the
            // configuration/data problem observable instead of disappearing
            // silently from every technician's screen.
            log.warn("Technician order is not eligible for claiming, type={}, id={}, reason={}",
                type, orderId, exception.getMessage());
        }
    }

    private DistServiceTechnician requireAvailableTechnician(Long userId) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if (!"AVAILABLE".equals(technician.getServiceStatus())) {
            throw new ServiceException("当前技师未开启接单状态");
        }
        return technician;
    }

    private IPage<TechnicianOrderVO> page(List<TechnicianOrderVO> records, TechnicianOrderQueryDTO query) {
        int pageNum = PageUtils.normalizePageNum(query == null ? null : query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query == null ? null : query.getPageSize(), 10, 100);
        int from = Math.min((pageNum - 1) * pageSize, records.size());
        int to = Math.min(from + pageSize, records.size());
        Page<TechnicianOrderVO> page = new Page<>(pageNum, pageSize, records.size());
        page.setRecords(records.subList(from, to));
        return page;
    }

    private TechnicianOrderVO rescueVo(DistRescueOrder order) {
        TechnicianOrderVO value = base(order.getId(), TechnicianOrderEligibilityService.ORDER_RESCUE, order.getOrderNo(), order.getOrderStatus(), order.getServiceName(), order.getContactName(), order.getContactPhone(), order.getFullAddress(), order.getTotalAmount(), order.getCreateTime());
        value.setCompletedAt(order.getFinishTime());
        return value;
    }

    private TechnicianOrderVO maintenanceVo(DistMaintenanceOrder order) {
        TechnicianOrderVO value = base(order.getId(), TechnicianOrderEligibilityService.ORDER_MAINTENANCE, order.getOrderNo(), order.getOrderStatus(), null, order.getContactName(), order.getContactPhone(), order.getFullAddress(), order.getTotalAmount(), order.getCreateTime());
        value.setAppointmentDate(order.getAppointmentDate());
        value.setAppointmentTime(order.getAppointmentTime());
        value.setCompletedAt(order.getFinishTime());
        return value;
    }

    private TechnicianOrderVO accessoryVo(DistAccessoryOrder order) {
        TechnicianOrderVO value = base(order.getId(), TechnicianOrderEligibilityService.ORDER_ACCESSORY, order.getOrderNo(), String.valueOf(order.getOrderStatus()), null, order.getReceiverName(), order.getReceiverPhone(), order.getReceiverAddress(), order.getPayAmount(), order.getCreateTime());
        value.setInstallationMethod(order.getInstallationMethod());
        value.setDeliveryMethod(order.getDeliveryMethod());
        value.setCompletedAt(order.getCompletedAt());
        return value;
    }

    private TechnicianOrderVO base(Long id, String type, String no, String status, String serviceName, String contactName,
                                   String contactPhone, String address, java.math.BigDecimal amount, java.util.Date createTime) {
        TechnicianOrderVO value = new TechnicianOrderVO();
        value.setId(id); value.setOrderType(type); value.setOrderNo(no); value.setOrderStatus(status); value.setServiceName(serviceName);
        value.setContactName(contactName); value.setContactPhone(contactPhone); value.setFullAddress(address); value.setTotalAmount(amount);
        value.setCreateTime(createTime == null ? null : LocalDateTime.ofInstant(createTime.toInstant(), ZoneId.systemDefault()));
        return value;
    }
}
