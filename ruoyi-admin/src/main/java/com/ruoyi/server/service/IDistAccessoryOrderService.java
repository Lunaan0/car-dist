package com.ruoyi.server.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistAccessoryOrder;

import com.ruoyi.server.enums.AccessoryOrderStatus;

import com.ruoyi.server.mapper.DistAccessoryOrderMapper;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistAccessoryOrder 表的 MyBatis-Plus 服务契约。 */
public interface IDistAccessoryOrderService extends IService<DistAccessoryOrder> {
    boolean isCancelledStatus(Integer status);
}
