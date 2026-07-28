package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.enums.MaintenanceOrderStatus;
import com.ruoyi.backend.enums.ServiceTechnicianSkill;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.service.DistMaintenanceOrderItemService;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistMaintenanceServiceService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * <p>
 * 上门维保预约订单 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
@RequiredArgsConstructor
public class DistMaintenanceOrderServiceImpl extends ServiceImpl<DistMaintenanceOrderMapper, DistMaintenanceOrder> implements IDistMaintenanceOrderService {

    private static final String DEL_FLAG_NORMAL = "0";

    private final IDistMaintenanceServiceService distMaintenanceServiceService;
    private final DistMaintenanceOrderItemService distMaintenanceOrderItemService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistMaintenanceOrder createAppOrder(Long distUserId, String contactName, String contactPhone, MaintenanceOrderDTO dto) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        if (dto == null || dto.getServiceIds() == null || dto.getServiceIds().isEmpty()) {
            throw new ServiceException("请至少选择一个维保服务项");
        }
        if (dto.getAppointmentDate() == null) {
            throw new ServiceException("预约日期不能为空");
        }
        if (StringUtils.isBlank(dto.getAppointmentTime())) {
            throw new ServiceException("预约时段不能为空");
        }
        if (StringUtils.isBlank(dto.getFullAddress())) {
            throw new ServiceException("上门地址不能为空");
        }
        if (StringUtils.isBlank(contactName)) {
            throw new ServiceException("联系人姓名不能为空");
        }
        if (StringUtils.isBlank(contactPhone)) {
            throw new ServiceException("联系人手机号不能为空");
        }

        List<Long> distinctServiceIds = new ArrayList<>(new LinkedHashSet<>(dto.getServiceIds()));
        List<DistMaintenanceService> services = distMaintenanceServiceService.list(new LambdaQueryWrapper<DistMaintenanceService>()
            .in(DistMaintenanceService::getId, distinctServiceIds)
            .eq(DistMaintenanceService::getDelFlag, DEL_FLAG_NORMAL)
            .eq(DistMaintenanceService::getStatus, "0"));
        if (services.size() != distinctServiceIds.size()) {
            throw new ServiceException("存在已停用或不存在的维保服务项，请刷新后重试");
        }

        Map<Long, DistMaintenanceService> serviceMap = services.stream()
            .collect(Collectors.toMap(DistMaintenanceService::getId, Function.identity()));

        BigDecimal totalAmount = BigDecimal.ZERO;
        int totalDuration = 0;
        LinkedHashSet<String> requiredSkillCodes = new LinkedHashSet<>();
        List<DistMaintenanceOrderItem> items = new ArrayList<>();
        for (Long serviceId : distinctServiceIds) {
            DistMaintenanceService service = serviceMap.get(serviceId);
            BigDecimal price = service.getPrice() == null ? BigDecimal.ZERO : service.getPrice();
            int duration = service.getEstimatedDuration() == null ? 0 : service.getEstimatedDuration();
            totalAmount = totalAmount.add(price);
            totalDuration += duration;
            requiredSkillCodes.addAll(normalizeRequiredSkills(service.getRequiredSkillCodes()));
            items.add(new DistMaintenanceOrderItem()
                .setServiceId(service.getId())
                .setServiceName(service.getServiceName())
                .setServiceDesc(service.getServiceDesc())
                .setPrice(price)
                .setQuantity(1)
                .setEstimatedDuration(duration)
                .setSubtotal(price));
        }

        DistMaintenanceOrder order = new DistMaintenanceOrder()
            .setOrderNo(generateOrderNo())
            .setUserId(distUserId)
            .setContactName(contactName)
            .setContactPhone(contactPhone)
            .setFullAddress(dto.getFullAddress())
            .setAppointmentDate(dto.getAppointmentDate())
            .setAppointmentTime(dto.getAppointmentTime())
            .setRequiredSkillCodes(String.join(",", requiredSkillCodes))
            .setEstimatedDuration(totalDuration)
            .setServiceFee(totalAmount)
            .setTotalAmount(totalAmount)
            .setOrderStatus(MaintenanceOrderStatus.WAITING.getCode())
            .setPayStatus("0")
            .setDelFlag(DEL_FLAG_NORMAL);
        if (!save(order)) {
            throw new ServiceException("提交上门维保预约失败");
        }

        items.forEach(item -> item.setOrderId(order.getId()));
        if (!items.isEmpty() && !distMaintenanceOrderItemService.saveBatch(items)) {
            throw new ServiceException("保存维保服务项明细失败");
        }
        return order;
    }

    @Override
    public List<DistMaintenanceOrder> listAppOrders(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        return list(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .eq(DistMaintenanceOrder::getDelFlag, DEL_FLAG_NORMAL)
            .orderByDesc(DistMaintenanceOrder::getId));
    }

    @Override
    public DistMaintenanceOrder getAppOrderDetail(Long distUserId, Long orderId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        DistMaintenanceOrder order = getOne(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .eq(DistMaintenanceOrder::getDelFlag, DEL_FLAG_NORMAL)
            .last("limit 1"));
        if (order == null) {
            throw new ServiceException("维保订单不存在");
        }
        return order;
    }

    @Override
    public void assignTechnician(Long orderId, Long technicianId, Long storeId) {
        if (storeId == null) {
            throw new ServiceException("派单技师未绑定有效门店");
        }
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode())
            .isNull(DistMaintenanceOrder::getTechnicianId)
            // 技师转店后不能用当前用户档案反推历史订单归属，因此必须与 technicianId 同时固化快照。
            .set(DistMaintenanceOrder::getTechnicianId, technicianId)
            .set(DistMaintenanceOrder::getStoreId, storeId))) {
            throw new ServiceException("维保订单状态已变化，请刷新后重试");
        }
    }

    @Override
    public void acceptByTechnician(Long orderId, Long technicianId) {
        transitionForTechnician(orderId, technicianId, MaintenanceOrderStatus.WAITING,
            MaintenanceOrderStatus.ACCEPTED, "维保订单已被改派或状态已变化，请刷新后重试");
    }

    @Override
    public void startByTechnician(Long orderId, Long technicianId) {
        transitionForTechnician(orderId, technicianId, MaintenanceOrderStatus.ACCEPTED,
            MaintenanceOrderStatus.SERVICING, "当前维保订单无法开始服务");
    }

    @Override
    public void completeFromAfterSale(Long orderId) {
        DistMaintenanceOrder order = requireOrder(orderId);
        MaintenanceOrderStatus current = MaintenanceOrderStatus.fromCode(order.getOrderStatus());
        if (current != MaintenanceOrderStatus.ACCEPTED && current != MaintenanceOrderStatus.SERVICING) {
            throw new ServiceException("仅已接单或服务中的维保工单可以完工");
        }
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getOrderStatus, current.getCode())
            .set(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.COMPLETED.getCode())
            .set(DistMaintenanceOrder::getFinishTime, java.time.LocalDateTime.now()))) {
            throw new ServiceException("维保工单状态已变化，请刷新后重试");
        }
    }

    @Override
    public void cancelAppOrder(Long distUserId, Long orderId, String reason) {
        DistMaintenanceOrder order = getAppOrderDetail(distUserId, orderId);
        cancelOrder(order, reason, false);
    }

    @Override
    public void cancelFromAfterSale(Long orderId, String reason) {
        cancelOrder(requireOrder(orderId), reason, true);
    }

    @Override
    public boolean isCompletedStatus(String status) {
        return MaintenanceOrderStatus.COMPLETED.getCode().equals(status);
    }

    @Override
    public long countPendingByUserId(Long userId) {
        return count(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, userId)
            .notIn(DistMaintenanceOrder::getOrderStatus,
                MaintenanceOrderStatus.COMPLETED.getCode(), MaintenanceOrderStatus.CANCELLED.getCode()));
    }

    @Override
    public boolean isCancelledStatus(String status) {
        return MaintenanceOrderStatus.CANCELLED.getCode().equals(status);
    }

    @Override
    public String resolveStatusText(String status) {
        MaintenanceOrderStatus orderStatus = MaintenanceOrderStatus.fromCode(status);
        return orderStatus == null ? "处理中" : orderStatus.getText();
    }

    private void transitionForTechnician(Long orderId, Long technicianId, MaintenanceOrderStatus expected,
                                         MaintenanceOrderStatus target, String errorMessage) {
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getTechnicianId, technicianId)
            .eq(DistMaintenanceOrder::getOrderStatus, expected.getCode())
            .set(DistMaintenanceOrder::getOrderStatus, target.getCode()))) {
            throw new ServiceException(errorMessage);
        }
    }

    private void cancelOrder(DistMaintenanceOrder order, String reason, boolean allowServicing) {
        MaintenanceOrderStatus current = MaintenanceOrderStatus.fromCode(order.getOrderStatus());
        boolean cancellable = current == MaintenanceOrderStatus.WAITING || current == MaintenanceOrderStatus.ACCEPTED
            || (allowServicing && current == MaintenanceOrderStatus.SERVICING);
        if (!cancellable) {
            throw new ServiceException("当前维保订单无法取消");
        }
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, order.getId())
            .eq(DistMaintenanceOrder::getOrderStatus, current.getCode())
            .set(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.CANCELLED.getCode())
            .set(DistMaintenanceOrder::getRemark, reason == null ? null : reason.trim()))) {
            throw new ServiceException("维保订单状态已变化，请刷新后重试");
        }
    }

    private DistMaintenanceOrder requireOrder(Long orderId) {
        DistMaintenanceOrder order = getById(orderId);
        if (order == null || !DEL_FLAG_NORMAL.equals(order.getDelFlag())) {
            throw new ServiceException("维保订单不存在");
        }
        return order;
    }

    /** 使用全局唯一的 Snowflake ID，避免“查询最大序号再加一”的并发碰撞。 */
    private String generateOrderNo() {
        return "MB" + IdWorker.getIdStr();
    }

    /** Rejects incomplete catalog configuration before an order can be created. */
    private java.util.Set<String> normalizeRequiredSkills(String configuredCodes) {
        if (StringUtils.isBlank(configuredCodes)) {
            throw new ServiceException("维保服务未配置必需技能，暂不能创建预约订单");
        }
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        for (String rawCode : configuredCodes.split(",")) {
            ServiceTechnicianSkill skill = ServiceTechnicianSkill.fromCode(rawCode);
            if (skill == null) {
                throw new ServiceException("维保服务配置了无效的必需技能");
            }
            codes.add(skill.name());
        }
        if (codes.isEmpty()) {
            throw new ServiceException("维保服务未配置必需技能，暂不能创建预约订单");
        }
        return codes;
    }
}
