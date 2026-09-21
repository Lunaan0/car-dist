package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.ruoyi.server.entity.domain.DistChargingOrderSnapshot;

import com.ruoyi.server.entity.domain.DistChargingOrder;

import com.ruoyi.server.enums.OrderStatus;

import com.ruoyi.server.mapper.DistChargingOrderMapper;

import com.ruoyi.server.mapper.DistChargingOrderSnapshotMapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.common.exception.ServiceException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistChargingOrderSnapshot 表的 MyBatis-Plus 服务契约。 */
public interface IDistChargingOrderSnapshotService extends IService<DistChargingOrderSnapshot> {
    void recordDeviceSnapshot(DistChargingOrderSnapshot snapshot);
}
