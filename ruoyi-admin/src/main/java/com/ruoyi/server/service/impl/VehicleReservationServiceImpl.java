package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarVehicle;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.CarVehicleInventoryStatus;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarVehicleMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.service.VehicleReservationService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** 实车预占状态机的唯一写入口。 */
@Service
@RequiredArgsConstructor
public class VehicleReservationServiceImpl implements VehicleReservationService {

    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarVehicleMapper vehicleMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CarVehicle reserveForOrder(Long orderId, boolean requireSelectedStore) {
        CarOrder order = requireOrder(orderId);
        CarOrderInfo info = requireOrderInfo(orderId);
        if (info.getVehicleId() != null) {
            CarVehicle existing = lockVehicle(info.getVehicleId());
            if (existing == null || !sameOrder(existing, orderId)
                || !isReservedOrLocked(existing.getInventoryStatus())) {
                throw new ServiceException("订单已绑定异常车辆，不能重复预占");
            }
            if (!java.util.Objects.equals(existing.getVariantId(), info.getVariantId())
                || !java.util.Objects.equals(normalize(existing.getVehicleColor()), normalize(info.getVehicleColor()))
                || (requireSelectedStore && !java.util.Objects.equals(existing.getStoreId(), order.getStoreId()))) {
                throw new ServiceException("订单已绑定车辆与车型、颜色或核销门店不一致");
            }
            return existing;
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getDeliveredTime() != null) {
            throw new ServiceException("已取消或已交付订单不能预占车辆");
        }
        CarVehicle vehicle = vehicleMapper.selectFirstAvailableForUpdate(
            info.getVariantId(), order.getStoreId(), info.getVehicleColor());
        if (vehicle == null) {
            throw new ServiceException("当前没有该配置和颜色的可售车辆");
        }
        if (requireSelectedStore && !java.util.Objects.equals(vehicle.getStoreId(), order.getStoreId())) {
            throw new ServiceException("核销门店当前没有该配置和颜色的可售车辆");
        }
        LocalDateTime now = LocalDateTime.now();
        int vehicleRows = vehicleMapper.update(null, new LambdaUpdateWrapper<CarVehicle>()
            .eq(CarVehicle::getId, vehicle.getId())
            .eq(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.AVAILABLE)
            .set(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.RESERVED)
            .set(CarVehicle::getReservedOrderId, orderId)
            .set(CarVehicle::getReservedTime, now)
            .set(CarVehicle::getReservationReleaseTime, null)
            .set(CarVehicle::getReservationReleaseReason, null)
            .set(CarVehicle::getUpdateBy, "vehicle-reservation"));
        if (vehicleRows != 1) {
            throw new ServiceException("车辆库存状态已变化，请刷新后重试");
        }
        if (orderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, orderId)
            .isNull(CarOrderInfo::getVehicleId)
            .set(CarOrderInfo::getVehicleId, vehicle.getId())
            .set(CarOrderInfo::getVin, vehicle.getVin())
            .set(CarOrderInfo::getVehicleColor, vehicle.getVehicleColor())) != 1) {
            throw new ServiceException("订单车辆快照已变化，请刷新后重试");
        }
        vehicle.setInventoryStatus(CarVehicleInventoryStatus.RESERVED);
        vehicle.setReservedOrderId(orderId);
        vehicle.setReservedTime(now);
        return vehicle;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CarVehicle promoteReservedToLocked(Long orderId, LocalDateTime lockedTime) {
        requireOrder(orderId);
        CarOrderInfo info = requireOrderInfo(orderId);
        if (info.getVehicleId() == null) {
            throw new ServiceException("订单尚未预占实车");
        }
        CarVehicle vehicle = lockVehicle(info.getVehicleId());
        if (vehicle == null || !java.util.Objects.equals(vehicle.getReservedOrderId(), orderId)
            || vehicle.getInventoryStatus() != CarVehicleInventoryStatus.RESERVED) {
            throw new ServiceException("车辆预占已失效，不能完成锁车");
        }
        LocalDateTime effectiveTime = lockedTime == null ? LocalDateTime.now() : lockedTime;
        if (vehicleMapper.update(null, new LambdaUpdateWrapper<CarVehicle>()
            .eq(CarVehicle::getId, vehicle.getId())
            .eq(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.RESERVED)
            .eq(CarVehicle::getReservedOrderId, orderId)
            .set(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.LOCKED)
            .set(CarVehicle::getReservedOrderId, null)
            .set(CarVehicle::getReservedTime, null)
            .set(CarVehicle::getLockedOrderId, orderId)
            .set(CarVehicle::getLockedTime, effectiveTime)
            .set(CarVehicle::getUpdateBy, "vehicle-lock")) != 1) {
            throw new ServiceException("车辆预占状态已变化，请刷新后重试");
        }
        vehicle.setInventoryStatus(CarVehicleInventoryStatus.LOCKED);
        vehicle.setReservedOrderId(null);
        vehicle.setReservedTime(null);
        vehicle.setLockedOrderId(orderId);
        vehicle.setLockedTime(effectiveTime);
        return vehicle;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void releaseForOrder(Long orderId, String reason) {
        CarOrder order = requireOrder(orderId);
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null || info.getVehicleId() == null) {
            return;
        }
        CarVehicle vehicle = lockVehicle(info.getVehicleId());
        if (vehicle == null) {
            throw new ServiceException("订单绑定车辆不存在，不能释放");
        }
        if (order.getDeliveredTime() != null || vehicle.getInventoryStatus() == CarVehicleInventoryStatus.DELIVERED) {
            throw new ServiceException("已交付车辆不能释放");
        }
        if (vehicle.getInventoryStatus() != CarVehicleInventoryStatus.RESERVED
            && vehicle.getInventoryStatus() != CarVehicleInventoryStatus.LOCKED) {
            throw new ServiceException("当前车辆状态不能释放");
        }
        boolean owned = java.util.Objects.equals(vehicle.getReservedOrderId(), orderId)
            || java.util.Objects.equals(vehicle.getLockedOrderId(), orderId);
        if (!owned) throw new ServiceException("车辆已被其他订单绑定，不能释放");
        if (vehicleMapper.update(null, new LambdaUpdateWrapper<CarVehicle>()
            .eq(CarVehicle::getId, vehicle.getId())
            .eq(CarVehicle::getInventoryStatus, vehicle.getInventoryStatus())
            .and(wrapper -> wrapper.eq(CarVehicle::getReservedOrderId, orderId)
                .or().eq(CarVehicle::getLockedOrderId, orderId))
            .set(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.AVAILABLE)
            .set(CarVehicle::getReservedOrderId, null)
            .set(CarVehicle::getReservedTime, null)
            .set(CarVehicle::getLockedOrderId, null)
            .set(CarVehicle::getLockedTime, null)
            .set(CarVehicle::getReservationReleaseTime, LocalDateTime.now())
            .set(CarVehicle::getReservationReleaseReason, reason == null ? "后台释放" : reason.trim())
            .set(CarVehicle::getUpdateBy, "vehicle-release")) != 1) {
            throw new ServiceException("释放车辆失败，请刷新后重试");
        }
        if (orderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, orderId)
            .eq(CarOrderInfo::getVehicleId, vehicle.getId())
            .set(CarOrderInfo::getVehicleId, null)
            .set(CarOrderInfo::getVin, null)) != 1) {
            throw new ServiceException("清理订单车辆绑定失败");
        }
    }

    @Override
    public String getOrderVehicleStatus(Long orderId) {
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null || info.getVehicleId() == null) return null;
        CarVehicle vehicle = vehicleMapper.selectById(info.getVehicleId());
        return vehicle == null || vehicle.getInventoryStatus() == null
            ? null : vehicle.getInventoryStatus().getCode();
    }

    @Override
    public long countLongReservedVehicles(int thresholdHours) {
        // 只统计仍处于预占状态且有预占时间的车辆；监控查询不参与库存状态变更。
        LocalDateTime cutoff = LocalDateTime.now().minusHours(thresholdHours);
        return vehicleMapper.selectCount(new LambdaQueryWrapper<CarVehicle>()
            .eq(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.RESERVED)
            .isNotNull(CarVehicle::getReservedTime)
            .le(CarVehicle::getReservedTime, cutoff));
    }

    private CarOrder requireOrder(Long orderId) {
        CarOrder order = orderMapper.selectByIdForUpdate(orderId);
        if (order == null) throw new ServiceException("购车订单不存在");
        return order;
    }

    private CarOrderInfo requireOrderInfo(Long orderId) {
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null) throw new ServiceException("订单价格快照不存在");
        return info;
    }

    private CarVehicle lockVehicle(Long vehicleId) {
        return vehicleMapper.selectOne(new LambdaQueryWrapper<CarVehicle>()
            .eq(CarVehicle::getId, vehicleId).last("FOR UPDATE"));
    }

    private boolean sameOrder(CarVehicle vehicle, Long orderId) {
        return java.util.Objects.equals(vehicle.getReservedOrderId(), orderId)
            || java.util.Objects.equals(vehicle.getLockedOrderId(), orderId);
    }

    private boolean isReservedOrLocked(CarVehicleInventoryStatus status) {
        return status == CarVehicleInventoryStatus.RESERVED || status == CarVehicleInventoryStatus.LOCKED;
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }
}
