package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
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
    private final TechnicianOrderEligibilityService eligibilityService;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;

    public IPage<TechnicianOrderVO> listAvailable(Long userId, TechnicianOrderQueryDTO query) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        // 暂停接单只限制新的抢单操作，不影响已认证技师进入工作台或查看自己的历史、处理中订单。
        // 待接列表在暂停期间返回空分页，避免管理端正常暂停操作被 App 误呈现为接口异常。
        if (!"AVAILABLE".equals(technician.getServiceStatus())) {
            return page(List.of(), query);
        }
        List<TechnicianOrderVO> records = new ArrayList<>();
        rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getDelFlag, "0").eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.PENDING.getCode())
                .isNull(DistRescueOrder::getTechnicianId)
                // 自主接单仅面向其他用户的服务需求。下单账号缺失的历史脏数据也不开放，
                // 以免技师通过待接列表承接本人或归属不明确的订单。
                .isNotNull(DistRescueOrder::getUserId).ne(DistRescueOrder::getUserId, userId)
                .orderByAsc(DistRescueOrder::getCreateTime))
            .forEach(order -> appendIfQualified(records, technician, TechnicianOrderEligibilityService.ORDER_RESCUE, order.getId(), () -> rescueVo(order)));
        maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getDelFlag, "0").eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode())
                .isNull(DistMaintenanceOrder::getTechnicianId)
                .isNotNull(DistMaintenanceOrder::getUserId).ne(DistMaintenanceOrder::getUserId, userId)
                .orderByAsc(DistMaintenanceOrder::getAppointmentDate).orderByAsc(DistMaintenanceOrder::getAppointmentTime))
            .forEach(order -> appendIfQualified(records, technician, TechnicianOrderEligibilityService.ORDER_MAINTENANCE, order.getId(), () -> maintenanceVo(order)));
        // 配件配送和到店安装没有指定技能门槛；已审核且空闲的技师均可承接。
        accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getDelFlag, "0").eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode())
                .isNull(DistAccessoryOrder::getTechnicianId)
                .isNotNull(DistAccessoryOrder::getUserId).ne(DistAccessoryOrder::getUserId, userId)
                .orderByAsc(DistAccessoryOrder::getPaidAt))
            .forEach(order -> records.add(accessoryVo(order)));
        records.sort(Comparator.comparing(TechnicianOrderVO::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())));
        return page(records, query);
    }

    @Transactional(rollbackFor = Exception.class)
    public void claim(Long userId, String orderType, Long orderId) {
        DistServiceTechnician technician = requireAvailableTechnician(userId);
        String type = eligibilityService.normalizeOrderType(orderType);
        Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
        if (!TechnicianOrderEligibilityService.ORDER_ACCESSORY.equals(type)) {
            technicianService.requireAssignable(technician.getId(), type, requiredSkills);
        }
        int rows;
        if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            rows = rescueOrderMapper.update(null, new LambdaUpdateWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getId, orderId).eq(DistRescueOrder::getDelFlag, "0")
                .eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.PENDING.getCode()).isNull(DistRescueOrder::getTechnicianId)
                // 列表过滤只是体验优化；条件更新必须再次保证技师不能通过接口承接自己下的订单。
                .isNotNull(DistRescueOrder::getUserId).ne(DistRescueOrder::getUserId, userId)
                // 门店归属由订单来源固化，技师可自由接单，不能按技师账号覆盖原门店业绩和可见范围。
                .set(DistRescueOrder::getTechnicianId, technician.getId()));
        } else if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            rows = maintenanceOrderMapper.update(null, new LambdaUpdateWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getId, orderId).eq(DistMaintenanceOrder::getDelFlag, "0")
                .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode()).isNull(DistMaintenanceOrder::getTechnicianId)
                .isNotNull(DistMaintenanceOrder::getUserId).ne(DistMaintenanceOrder::getUserId, userId)
                // 同上：仅写入承接技师，保留订单已有的门店归属快照。
                .set(DistMaintenanceOrder::getTechnicianId, technician.getId()));
        } else {
            rows = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getId, orderId).eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode()).isNull(DistAccessoryOrder::getTechnicianId)
                .isNotNull(DistAccessoryOrder::getUserId).ne(DistAccessoryOrder::getUserId, userId)
                .set(DistAccessoryOrder::getTechnicianId, technician.getId()));
        }
        if (rows != 1) {
            throw new ServiceException("订单不可承接、已被其他技师承接或状态已变化，请刷新后重试");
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
            // 可见列表必须使用与真正领取相同的服务域、审核状态和具体技能校验。
            technicianService.requireAssignable(technician.getId(), type, requiredSkills);
            TechnicianOrderVO order = supplier.get();
            order.setRequiredSkillCodes(new ArrayList<>(requiredSkills));
            records.add(order);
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
