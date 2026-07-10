package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.service.IDistMaintenanceOrderItemService;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistMaintenanceServiceService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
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
    private static final String STATUS_WAITING = "0";
    private static final String STATUS_ACCEPTED = "1";
    private static final String STATUS_SERVICING = "2";
    private static final String STATUS_COMPLETED = "3";
    private static final String STATUS_CANCELLED = "4";

    private final IDistMaintenanceServiceService distMaintenanceServiceService;
    private final IDistMaintenanceOrderItemService distMaintenanceOrderItemService;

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
        List<DistMaintenanceOrderItem> items = new ArrayList<>();
        for (Long serviceId : distinctServiceIds) {
            DistMaintenanceService service = serviceMap.get(serviceId);
            BigDecimal price = service.getPrice() == null ? BigDecimal.ZERO : service.getPrice();
            int duration = service.getEstimatedDuration() == null ? 0 : service.getEstimatedDuration();
            totalAmount = totalAmount.add(price);
            totalDuration += duration;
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
            .setEstimatedDuration(totalDuration)
            .setServiceFee(totalAmount)
            .setTotalAmount(totalAmount)
            .setOrderStatus(STATUS_WAITING)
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
    public long countPendingByUserId(Long userId) {
        return count(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, userId)
            .notIn(DistMaintenanceOrder::getOrderStatus, STATUS_COMPLETED, STATUS_CANCELLED));
    }

    @Override
    public boolean isCancelledStatus(String status) {
        return STATUS_CANCELLED.equals(status);
    }

    @Override
    public String resolveStatusText(String status) {
        if (STATUS_WAITING.equals(status)) {
            return "待接单";
        }
        if (STATUS_ACCEPTED.equals(status)) {
            return "已接单";
        }
        if (STATUS_SERVICING.equals(status)) {
            return "服务中";
        }
        if (STATUS_COMPLETED.equals(status)) {
            return "已完成";
        }
        if (STATUS_CANCELLED.equals(status)) {
            return "已取消";
        }
        return "处理中";
    }

    /**
     * 维保订单编号单独使用 MB 前缀，避免和购车订单、公充订单串号。
     * 序号按日递增，便于后台运营肉眼定位当天工单。
     */
    private String generateOrderNo() {
        String datePrefix = "MB" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        DistMaintenanceOrder latest = getOne(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .likeRight(DistMaintenanceOrder::getOrderNo, datePrefix)
            .orderByDesc(DistMaintenanceOrder::getOrderNo)
            .last("limit 1"));
        int seq = 1;
        if (latest != null && StringUtils.isNotEmpty(latest.getOrderNo())
            && latest.getOrderNo().length() == datePrefix.length() + 6) {
            try {
                seq = Integer.parseInt(latest.getOrderNo().substring(datePrefix.length())) + 1;
            } catch (NumberFormatException ignored) {
                // 旧数据编号不规范时退回当日首单，保证不会因为脏数据导致无法下单。
            }
        }
        return datePrefix + String.format("%06d", seq);
    }
}
