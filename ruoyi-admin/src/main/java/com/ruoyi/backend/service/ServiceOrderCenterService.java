package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.ruoyi.backend.entity.dto.ServiceOrderPageDTO;
import com.ruoyi.backend.entity.vo.ServiceOrderVO;
import com.ruoyi.backend.entity.vo.ServiceOrderItemVO;
import com.ruoyi.backend.enums.MaintenanceOrderStatus;
import com.ruoyi.backend.enums.RescueOrderStatus;
import com.ruoyi.backend.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderProgressMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ServiceOrderCenterService {
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistAccessoryOrderItemMapper accessoryOrderItemMapper;
    private final DistChargingOrderMapper chargingOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistRescueOrderProgressMapper rescueOrderProgressMapper;

    public IPage<ServiceOrderVO> list(ServiceOrderPageDTO query) {
        query = query == null ? new ServiceOrderPageDTO() : query;
        String type = normalizeType(query.getOrderType());
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 10, 100);
        if ("accessory".equals(type)) {
            Page<DistAccessoryOrder> page = new Page<>(pageNum, pageSize);
            return accessoryOrderMapper.selectPage(page, new LambdaQueryWrapper<DistAccessoryOrder>()
                    .like(query.getOrderNo() != null, DistAccessoryOrder::getOrderNo, query.getOrderNo())
                    .eq(query.getUserId() != null, DistAccessoryOrder::getUserId, query.getUserId())
                    .eq(query.getOrderStatus() != null, DistAccessoryOrder::getOrderStatus, query.getOrderStatus())
                    .orderByDesc(DistAccessoryOrder::getCreateTime)).convert(this::accessoryVo);
        }
        if ("charging".equals(type)) {
            Page<DistChargingOrder> page = new Page<>(pageNum, pageSize);
            return chargingOrderMapper.selectPage(page, new LambdaQueryWrapper<DistChargingOrder>()
                    .like(query.getOrderNo() != null, DistChargingOrder::getOrderNo, query.getOrderNo())
                    .eq(query.getUserId() != null, DistChargingOrder::getUserId, query.getUserId())
                    .eq(query.getOrderStatus() != null, DistChargingOrder::getOrderStatus, query.getOrderStatus())
                    .orderByDesc(DistChargingOrder::getCreateTime)).convert(this::chargingVo);
        }
        if ("maintenance".equals(type)) {
            Page<DistMaintenanceOrder> page = new Page<>(pageNum, pageSize);
            return maintenanceOrderMapper.selectPage(page, new LambdaQueryWrapper<DistMaintenanceOrder>()
                    .like(query.getOrderNo() != null, DistMaintenanceOrder::getOrderNo, query.getOrderNo())
                    .eq(query.getUserId() != null, DistMaintenanceOrder::getUserId, query.getUserId())
                    .eq(query.getOrderStatus() != null, DistMaintenanceOrder::getOrderStatus, query.getOrderStatus())
                    .orderByDesc(DistMaintenanceOrder::getCreateTime)).convert(this::maintenanceVo);
        }
        Page<DistRescueOrder> page = new Page<>(pageNum, pageSize);
        return rescueOrderMapper.selectPage(page, new LambdaQueryWrapper<DistRescueOrder>()
                .like(query.getOrderNo() != null, DistRescueOrder::getOrderNo, query.getOrderNo())
                .eq(query.getUserId() != null, DistRescueOrder::getUserId, query.getUserId())
                .eq(query.getOrderStatus() != null, DistRescueOrder::getOrderStatus, query.getOrderStatus())
                .orderByDesc(DistRescueOrder::getCreateTime)).convert(this::rescueVo);
    }

    public ServiceOrderVO getDetail(String orderType, Long id) {
        String type = normalizeType(orderType);
        ServiceOrderVO result;
        if ("accessory".equals(type)) {
            result = accessoryVo(accessoryOrderMapper.selectById(id));
            if (result != null) {
                result.setAccessoryItems(accessoryOrderItemMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrderItem>()
                                .eq(DistAccessoryOrderItem::getOrderId, id))
                        .stream()
                        .map(this::accessoryItemVo)
                        .collect(Collectors.toList()));
            }
        }
        else if ("charging".equals(type)) result = chargingVo(chargingOrderMapper.selectById(id));
        else if ("maintenance".equals(type)) result = maintenanceVo(maintenanceOrderMapper.selectById(id));
        else result = rescueVo(rescueOrderMapper.selectById(id));
        if (result == null) throw new ServiceException("订单不存在");
        return result;
    }

    /**
     * 后台人工推进维保订单的下一个状态。接口不接收目标状态，避免调用方跳过状态机或将终态订单回退。
     * 任一非终态推进前均必须已有接单技师；后台人工推进不校验预约时间，
     * 由管理员在确认不可逆提示后决定是否提前推进；
     * 服务完成时同步写入完成时间，供支付、评价和历史排序使用。
     */
    @Transactional(rollbackFor = Exception.class)
    public ServiceOrderVO advanceMaintenanceOrderStatus(Long id) {
        DistMaintenanceOrder order = maintenanceOrderMapper.selectById(id);
        if (order == null || !"0".equals(order.getDelFlag())) {
            throw new ServiceException("维保订单不存在");
        }
        MaintenanceOrderStatus current = MaintenanceOrderStatus.fromCode(order.getOrderStatus());
        if (current == null) {
            throw new ServiceException("维保订单状态无效，无法推进");
        }
        assertAdminAdvanceAllowed(order);
        MaintenanceOrderStatus next = switch (current) {
            case WAITING -> MaintenanceOrderStatus.ACCEPTED;
            case ACCEPTED -> MaintenanceOrderStatus.SERVICING;
            case SERVICING -> MaintenanceOrderStatus.COMPLETED;
            case COMPLETED, CANCELLED -> throw new ServiceException("当前维保订单已处于终态，无法继续推进");
        };
        LambdaUpdateWrapper<DistMaintenanceOrder> update = new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, id)
            .eq(DistMaintenanceOrder::getDelFlag, "0")
            .isNotNull(DistMaintenanceOrder::getTechnicianId)
            .eq(DistMaintenanceOrder::getOrderStatus, current.getCode())
            .set(DistMaintenanceOrder::getOrderStatus, next.getCode());
        LocalDateTime finishTime = next == MaintenanceOrderStatus.COMPLETED ? LocalDateTime.now() : null;
        if (finishTime != null) update.set(DistMaintenanceOrder::getFinishTime, finishTime);
        if (maintenanceOrderMapper.update(null, update) != 1) {
            throw new ServiceException("维保订单状态已变化，请刷新后重试");
        }
        order.setOrderStatus(next.getCode());
        if (finishTime != null) order.setFinishTime(finishTime);
        return maintenanceVo(order);
    }

    /**
     * 后台人工将救援订单推进到下一状态，并同步写入车主可见的救援进度。
     * 接口不接收目标状态，避免跳过“赶来中”或“救援中”，也防止终态订单被回退。
     * 任一非终态推进前均必须已经派单；更新条件包含原状态和技师，用于处理管理员重复点击或并发操作。
     */
    @Transactional(rollbackFor = Exception.class)
    public ServiceOrderVO advanceRescueOrderStatus(Long id, Long operatorId, String operatorName) {
        DistRescueOrder order = rescueOrderMapper.selectById(id);
        if (order == null || !"0".equals(order.getDelFlag())) {
            throw new ServiceException("救援订单不存在");
        }
        RescueOrderStatus current = RescueOrderStatus.fromCode(order.getOrderStatus());
        if (current == null) {
            throw new ServiceException("救援订单状态无效，无法推进");
        }
        if (order.getTechnicianId() == null) {
            throw new ServiceException("请先为救援订单指派接单技师");
        }
        RescueOrderStatus next = switch (current) {
            case PENDING -> RescueOrderStatus.ON_THE_WAY;
            case ON_THE_WAY -> RescueOrderStatus.RESCUING;
            case RESCUING -> RescueOrderStatus.COMPLETED;
            case COMPLETED, CANCELLED -> throw new ServiceException("当前救援订单已处于终态，无法继续推进");
        };
        LocalDateTime finishTime = next == RescueOrderStatus.COMPLETED ? LocalDateTime.now() : null;
        LambdaUpdateWrapper<DistRescueOrder> update = new LambdaUpdateWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, id)
            .eq(DistRescueOrder::getDelFlag, "0")
            .isNotNull(DistRescueOrder::getTechnicianId)
            .eq(DistRescueOrder::getOrderStatus, current.getCode())
            .set(DistRescueOrder::getOrderStatus, next.getCode());
        if (finishTime != null) {
            update.set(DistRescueOrder::getFinishTime, finishTime);
        }
        if (rescueOrderMapper.update(null, update) != 1) {
            throw new ServiceException("救援订单状态已变化，请刷新后重试");
        }
        DistRescueOrderProgress progress = new DistRescueOrderProgress()
            .setOrderId(id)
            .setProgressStatus(next.getCode())
            .setProgressDesc(rescueProgressDescription(next))
            .setOperatorId(operatorId)
            .setOperatorName(operatorName);
        if (rescueOrderProgressMapper.insert(progress) != 1) {
            throw new ServiceException("保存救援进度失败");
        }
        order.setOrderStatus(next.getCode());
        if (finishTime != null) {
            order.setFinishTime(finishTime);
        }
        return rescueVo(order);
    }

    private String rescueProgressDescription(RescueOrderStatus status) {
        return switch (status) {
            case ON_THE_WAY -> "后台已确认派单，救援技师正在赶往现场";
            case RESCUING -> "救援技师已到达现场，开始实施救援";
            case COMPLETED -> "道路救援已完成";
            default -> throw new ServiceException("不支持写入当前救援进度");
        };
    }

    private void assertAdminAdvanceAllowed(DistMaintenanceOrder order) {
        if (order.getTechnicianId() == null) {
            throw new ServiceException("请先为维保订单指派接单技师");
        }
    }

    /**
     * 售后部确认配件已配送或安装完成。
     * 配件订单的支付与履约是两条独立状态，只有已付款且处于处理中才能完成，
     * 防止未付款订单被误记为已履约，也防止已取消订单被重新推进。
     */
    @Transactional(rollbackFor = Exception.class)
    public void completeAccessoryFulfillment(Long id) {
        DistAccessoryOrder order = accessoryOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("配件订单不存在");
        }
        if (order.getOrderStatus() == null || order.getOrderStatus() != 1) {
            throw new ServiceException("只有处理中配件订单可以完成履约");
        }
        if (order.getPaidAt() == null) {
            throw new ServiceException("配件订单尚未完成支付，不能确认履约");
        }
        int affectedRows = accessoryOrderMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getId, id)
            .eq(DistAccessoryOrder::getOrderStatus, 1)
            .isNotNull(DistAccessoryOrder::getPaidAt)
            .set(DistAccessoryOrder::getOrderStatus, 2)
            .set(DistAccessoryOrder::getCompletedAt, LocalDateTime.now()));
        if (affectedRows != 1) {
            throw new ServiceException("配件订单状态已变化，请刷新后重试");
        }
    }

    /**
     * 对后台订单中心执行统一逻辑删除。只有已完成或已取消的订单才允许删除，
     * 防止待付款、处理中或服务中的订单在运营视图中被误隐藏。
     */
    @Transactional(rollbackFor = Exception.class)
    public void softDelete(String orderType, Long id) {
        if (id == null) {
            throw new ServiceException("订单ID不能为空");
        }
        String type = normalizeType(orderType);
        int affectedRows;
        if ("accessory".equals(type)) {
            DistAccessoryOrder order = accessoryOrderMapper.selectById(id);
            assertDeletable(order != null && isAccessoryFinalStatus(order.getOrderStatus()));
            affectedRows = accessoryOrderMapper.deleteById(id);
        } else if ("charging".equals(type)) {
            DistChargingOrder order = chargingOrderMapper.selectById(id);
            assertDeletable(order != null && isChargingFinalStatus(order));
            affectedRows = chargingOrderMapper.deleteById(id);
        } else if ("maintenance".equals(type)) {
            DistMaintenanceOrder order = maintenanceOrderMapper.selectById(id);
            assertDeletable(order != null && isServiceFinalStatus(order.getOrderStatus()));
            affectedRows = maintenanceOrderMapper.deleteById(id);
        } else {
            DistRescueOrder order = rescueOrderMapper.selectById(id);
            assertDeletable(order != null && isServiceFinalStatus(order.getOrderStatus()));
            affectedRows = rescueOrderMapper.deleteById(id);
        }
        if (affectedRows != 1) {
            throw new ServiceException("订单不存在或已删除，请刷新后重试");
        }
    }

    private String normalizeType(String type) {
        if ("accessory".equals(type) || "charging".equals(type) || "maintenance".equals(type) || "rescue".equals(type)) return type;
        throw new ServiceException("订单类型不合法");
    }
    private void assertDeletable(boolean deletable) { if (!deletable) throw new ServiceException("仅已完成或已取消的订单可删除"); }
    private boolean isAccessoryFinalStatus(Integer status) { return status != null && (status == 2 || status == 3); }
    private boolean isChargingFinalStatus(DistChargingOrder order) { return order.getOrderStatus() == com.ruoyi.backend.enums.OrderStatus.COMPLETED || order.getOrderStatus() == com.ruoyi.backend.enums.OrderStatus.CANCELED; }
    private boolean isServiceFinalStatus(String status) { return "3".equals(status) || "4".equals(status); }
    private ServiceOrderVO accessoryVo(DistAccessoryOrder x) {
        if (x == null) return null;
        ServiceOrderVO v = base(x.getId(), "accessory", x.getOrderNo(), x.getUserId(),
                toNullableString(x.getOrderStatus()), null, x.getTotalAmount(), x.getCreateTime());
        v.setContactName(x.getReceiverName());
        v.setContactPhone(x.getReceiverPhone());
        v.setSummary(x.getReceiverAddress());
        // Installation and delivery are order snapshots. Returning them avoids inferring historical fulfilment from current store settings.
        v.setInstallationMethod(x.getInstallationMethod());
        v.setDeliveryMethod(x.getDeliveryMethod());
        v.setCancelReason(x.getCancelReason());
        v.setStoreId(x.getStoreId());
        v.setSalesmanId(x.getSalesmanId());
        v.setTechnicianId(x.getTechnicianId());
        v.setPayType(x.getPayType());
        v.setDiscountAmount(x.getDiscountAmount());
        v.setPayAmount(x.getPayAmount());
        v.setPaymentExpireTime(x.getPaymentExpireTime());
        v.setCanceledAt(x.getCanceledAt());
        v.setPaidAt(x.getPaidAt());
        v.setShippedAt(x.getShippedAt());
        v.setInstalledAt(x.getInstalledAt());
        v.setCompletedAt(x.getCompletedAt());
        return v;
    }
    private ServiceOrderItemVO accessoryItemVo(DistAccessoryOrderItem item) {
        ServiceOrderItemVO v = new ServiceOrderItemVO();
        v.setAccessoryName(item.getAccessoryName());
        v.setAccessoryImage(item.getAccessoryImage());
        v.setCategoryName(item.getCategoryName());
        v.setPrice(item.getPrice());
        v.setQuantity(item.getQuantity());
        v.setTotalAmount(item.getTotalAmount());
        return v;
    }
    private ServiceOrderVO chargingVo(DistChargingOrder x) {
        if (x == null) return null;
        ServiceOrderVO v = base(x.getId(), "charging", x.getOrderNo(), x.getUserId(),
                toNullableString(x.getOrderStatus()), toNullableString(x.getPayStatus()), x.getTotalAmount(), x.getCreateTime());
        v.setSummary("站点ID: " + x.getStationId() + " / 充电桩ID: " + x.getPileId());
        v.setStationId(x.getStationId());
        v.setPileId(x.getPileId());
        v.setStartTime(x.getStartTime());
        v.setEndTime(x.getEndTime());
        v.setDurationMin(x.getDurationMin());
        v.setElectricityKwh(x.getElectricityKwh());
        v.setStartSoc(x.getStartSoc());
        v.setEndSoc(x.getEndSoc());
        v.setBillingMode(toNullableString(x.getBillingMode()));
        v.setElectricityFeeBillingMode(toNullableString(x.getElectricityFeeBillingMode()));
        v.setServiceFeeBillingMode(toNullableString(x.getServiceFeeBillingMode()));
        v.setElectricityFeeRate(x.getElectricityFeeRate());
        v.setServiceFeeRate(x.getServiceFeeRate());
        v.setElectricityFee(x.getElectricityFee());
        v.setServiceFee(x.getServiceFee());
        v.setParkingFee(x.getParkingFee());
        v.setPayWay(toNullableString(x.getPayWay()));
        v.setPayTime(x.getPayTime());
        v.setReviewScore(x.getReviewScore());
        v.setReviewContent(x.getReviewContent());
        v.setReviewTime(x.getReviewTime());
        return v;
    }

    private ServiceOrderVO maintenanceVo(DistMaintenanceOrder x) {
        if (x == null) return null;
        ServiceOrderVO v = base(x.getId(), "maintenance", x.getOrderNo(), x.getUserId(), x.getOrderStatus(), x.getPayStatus(), x.getTotalAmount(), x.getCreateTime());
        v.setContactName(x.getContactName());
        v.setContactPhone(x.getContactPhone());
        v.setSummary(x.getAppointmentDate() + " " + x.getAppointmentTime() + " / " + x.getFullAddress());
        v.setStoreId(x.getStoreId());
        v.setTechnicianId(x.getTechnicianId());
        v.setAppointmentDate(x.getAppointmentDate());
        v.setAppointmentTime(x.getAppointmentTime());
        v.setRequiredSkillCodes(x.getRequiredSkillCodes());
        v.setEstimatedDuration(x.getEstimatedDuration());
        v.setServiceFee(x.getServiceFee());
        v.setFinishTime(x.getFinishTime());
        v.setReviewed(x.getReviewed());
        v.setReviewScore(x.getReviewScore());
        v.setReviewContent(x.getReviewContent());
        v.setReviewImages(x.getReviewImages());
        v.setReviewTime(x.getReviewTime());
        return v;
    }

    private ServiceOrderVO rescueVo(DistRescueOrder x) {
        if (x == null) return null;
        ServiceOrderVO v = base(x.getId(), "rescue", x.getOrderNo(), x.getUserId(), x.getOrderStatus(), x.getPayStatus(), x.getTotalAmount(), x.getCreateTime());
        v.setContactName(x.getContactName());
        v.setContactPhone(x.getContactPhone());
        v.setSummary(x.getServiceName() + " / " + x.getFullAddress());
        v.setStoreId(x.getStoreId());
        v.setTechnicianId(x.getTechnicianId());
        v.setServiceId(x.getServiceId());
        v.setServiceName(x.getServiceName());
        v.setRequiredSkillCodes(x.getRequiredSkillCodes());
        v.setFaultDesc(x.getFaultDesc());
        v.setLongitude(x.getLongitude());
        v.setLatitude(x.getLatitude());
        v.setDistance(x.getDistance());
        v.setEstimatedArrivalMin(x.getEstimatedArrivalMin());
        v.setPayWay(x.getPayWay());
        v.setPaidTime(x.getPaidTime());
        v.setFinishTime(x.getFinishTime());
        v.setCancelReason(x.getCancelReason());
        v.setReviewed(x.getReviewed());
        v.setReviewScore(x.getReviewScore());
        v.setReviewContent(x.getReviewContent());
        v.setReviewImages(x.getReviewImages());
        v.setReviewTime(x.getReviewTime());
        return v;
    }
    private String toNullableString(Object value) { return value == null ? null : value.toString(); }
    private ServiceOrderVO base(Long id,String type,String no,Long userId,String status,String pay,java.math.BigDecimal amount,Date time){ServiceOrderVO v=new ServiceOrderVO();v.setId(id);v.setOrderType(type);v.setOrderNo(no);v.setUserId(userId);v.setOrderStatus(status);v.setPayStatus(pay);v.setTotalAmount(amount);v.setCreateTime(time);return v;}
}
