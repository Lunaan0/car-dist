package com.ruoyi.server.service;

import com.ruoyi.server.entity.domain.CarVehicle;

import java.time.LocalDateTime;

/**
 * 购车订单实车预占与正式锁车服务。
 *
 * <p>所有支付、合同和后台补偿入口都必须复用本服务，避免各入口各自拼接库存条件导致一车多单。</p>
 */
public interface VehicleReservationService {

    /** 为订单原子预占一台同配置同颜色实车。 */
    CarVehicle reserveForOrder(Long orderId, boolean requireSelectedStore);

    /** 将订单已预占车辆原子提升为正式锁定。 */
    CarVehicle promoteReservedToLocked(Long orderId, LocalDateTime lockedTime);

    /** 释放该订单仍绑定的预占或锁定车辆；重复调用必须幂等。 */
    void releaseForOrder(Long orderId, String reason);

    /** 返回订单当前车辆库存状态，订单未绑定车辆时返回 null。 */
    String getOrderVehicleStatus(Long orderId);

    /** 只统计预占超过指定小时数的实车，不自动释放库存。 */
    long countLongReservedVehicles(int thresholdHours);
}
