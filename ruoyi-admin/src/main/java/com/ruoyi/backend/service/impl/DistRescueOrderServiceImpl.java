package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.ruoyi.backend.entity.domain.DistRescueService;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.service.IDistRescueOrderProgressService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.IDistRescueServiceService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * <p>
 * 救援订单 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
@RequiredArgsConstructor
public class DistRescueOrderServiceImpl extends ServiceImpl<DistRescueOrderMapper, DistRescueOrder> implements IDistRescueOrderService {

    private static final String DEL_FLAG_NORMAL = "0";
    private static final String STATUS_CONFIRMED = "0";
    private static final String STATUS_ON_THE_WAY = "1";
    private static final String STATUS_RESCUING = "2";
    private static final String STATUS_COMPLETED = "3";
    private static final String STATUS_CANCELLED = "4";

    private final IDistRescueServiceService distRescueServiceService;
    private final IDistRescueOrderProgressService distRescueOrderProgressService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistRescueOrder createAppOrder(Long distUserId,
                                          String contactName,
                                          String contactPhone,
                                          Long serviceId,
                                          String faultDesc,
                                          BigDecimal longitude,
                                          BigDecimal latitude,
                                          String fullAddress) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        if (serviceId == null) {
            throw new ServiceException("请选择救援服务");
        }
        if (StringUtils.isBlank(fullAddress)) {
            throw new ServiceException("救援地址不能为空");
        }
        if (StringUtils.isBlank(contactName)) {
            throw new ServiceException("联系人姓名不能为空");
        }
        if (StringUtils.isBlank(contactPhone)) {
            throw new ServiceException("联系人手机号不能为空");
        }

        DistRescueService service = distRescueServiceService.getOne(new LambdaQueryWrapper<DistRescueService>()
            .eq(DistRescueService::getId, serviceId)
            .eq(DistRescueService::getStatus, "0")
            .last("limit 1"));
        if (service == null) {
            throw new ServiceException("所选救援服务不存在或已停用");
        }

        DistRescueOrder order = new DistRescueOrder()
            .setOrderNo(generateOrderNo())
            .setUserId(distUserId)
            .setServiceId(service.getId())
            .setServiceName(service.getServiceName())
            .setFaultDesc(faultDesc)
            .setLongitude(longitude)
            .setLatitude(latitude)
            .setFullAddress(fullAddress)
            .setContactName(contactName)
            .setContactPhone(contactPhone)
            .setEstimatedArrivalMin(30)
            .setTotalAmount(service.getStartPrice() == null ? BigDecimal.ZERO : service.getStartPrice())
            .setOrderStatus(STATUS_CONFIRMED)
            .setDelFlag(DEL_FLAG_NORMAL);
        if (!save(order)) {
            throw new ServiceException("提交道路救援失败");
        }

        DistRescueOrderProgress progress = new DistRescueOrderProgress()
            .setOrderId(order.getId())
            .setProgressStatus(STATUS_CONFIRMED)
            .setProgressDesc("用户已提交道路救援申请，等待平台确认")
            .setOperatorId(distUserId)
            .setOperatorName(contactName);
        if (!distRescueOrderProgressService.save(progress)) {
            throw new ServiceException("保存救援进度失败");
        }
        return order;
    }

    @Override
    public List<DistRescueOrder> listAppOrders(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        return list(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getUserId, distUserId)
            .eq(DistRescueOrder::getDelFlag, DEL_FLAG_NORMAL)
            .orderByDesc(DistRescueOrder::getId));
    }

    @Override
    public DistRescueOrder getAppOrderDetail(Long distUserId, Long orderId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        DistRescueOrder order = getOne(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, orderId)
            .eq(DistRescueOrder::getUserId, distUserId)
            .eq(DistRescueOrder::getDelFlag, DEL_FLAG_NORMAL)
            .last("limit 1"));
        if (order == null) {
            throw new ServiceException("救援订单不存在");
        }
        return order;
    }

    @Override
    public long countPendingByUserId(Long userId) {
        return count(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getUserId, userId)
            .notIn(DistRescueOrder::getOrderStatus, STATUS_COMPLETED, STATUS_CANCELLED));
    }

    @Override
    public boolean isCancelledStatus(String status) {
        return STATUS_CANCELLED.equals(status);
    }

    @Override
    public String resolveStatusText(String status) {
        if (STATUS_CONFIRMED.equals(status)) {
            return "已确认";
        }
        if (STATUS_ON_THE_WAY.equals(status)) {
            return "赶来中";
        }
        if (STATUS_RESCUING.equals(status)) {
            return "救援中";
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
     * 道路救援订单单独使用 RO 前缀。
     * 这里保留按日递增的可读编号，方便客服和调度在电话沟通时直接核对工单。
     */
    private String generateOrderNo() {
        String datePrefix = "RO" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        DistRescueOrder latest = getOne(new LambdaQueryWrapper<DistRescueOrder>()
            .likeRight(DistRescueOrder::getOrderNo, datePrefix)
            .orderByDesc(DistRescueOrder::getOrderNo)
            .last("limit 1"));
        int seq = 1;
        if (latest != null && StringUtils.isNotEmpty(latest.getOrderNo())
            && latest.getOrderNo().length() == datePrefix.length() + 6) {
            try {
                seq = Integer.parseInt(latest.getOrderNo().substring(datePrefix.length())) + 1;
            } catch (NumberFormatException ignored) {
                // 历史脏编号不应阻塞新订单创建。
            }
        }
        return datePrefix + String.format("%06d", seq);
    }
}
