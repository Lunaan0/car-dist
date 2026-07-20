package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistChargingOrderSnapshot;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistChargingOrderSnapshotMapper;
import com.ruoyi.backend.service.IDistChargingOrderSnapshotService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * <p>
 * 充电订单实时快照表 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Service
@RequiredArgsConstructor
public class DistChargingOrderSnapshotServiceImpl extends ServiceImpl<DistChargingOrderSnapshotMapper, DistChargingOrderSnapshot> implements IDistChargingOrderSnapshotService {

    private final DistChargingOrderMapper chargingOrderMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordDeviceSnapshot(DistChargingOrderSnapshot snapshot) {
        if (snapshot == null || snapshot.getOrderId() == null || snapshot.getPileId() == null) {
            throw new ServiceException("设备快照必须包含订单和充电桩信息");
        }
        if (snapshot.getRecordTime() == null || snapshot.getElectricityKwh() == null
            || snapshot.getElectricityKwh().compareTo(BigDecimal.ZERO) < 0) {
            throw new ServiceException("设备快照的记录时间和充电电量不合法");
        }

        DistChargingOrder order = chargingOrderMapper.selectById(snapshot.getOrderId());
        if (order == null || order.getOrderStatus() != OrderStatus.CHARGING
            || !snapshot.getPileId().equals(order.getPileId())) {
            throw new ServiceException("设备快照与充电中订单不匹配");
        }
        if (order.getStartTime() != null && snapshot.getRecordTime().isBefore(order.getStartTime())) {
            throw new ServiceException("设备快照时间早于订单开始时间");
        }

        DistChargingOrderSnapshot latest = getOne(new LambdaQueryWrapper<DistChargingOrderSnapshot>()
            .eq(DistChargingOrderSnapshot::getOrderId, snapshot.getOrderId())
            .orderByDesc(DistChargingOrderSnapshot::getRecordTime)
            .last("LIMIT 1"), false);
        if (latest != null && latest.getRecordTime() != null
            && snapshot.getRecordTime().isBefore(latest.getRecordTime())) {
            throw new ServiceException("设备快照时间不能早于上一条记录");
        }
        if (latest != null && latest.getElectricityKwh() != null
            && snapshot.getElectricityKwh().compareTo(latest.getElectricityKwh()) < 0) {
            // 累计电量回退通常代表设备重置、乱序回调或异常数据，不能用于订单结算。
            throw new ServiceException("设备快照累计电量不能小于上一条记录");
        }

        if (!save(snapshot)) {
            throw new ServiceException("保存充电设备快照失败");
        }
    }

}
