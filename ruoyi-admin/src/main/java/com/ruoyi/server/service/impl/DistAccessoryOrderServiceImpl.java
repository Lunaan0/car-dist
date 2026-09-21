package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistAccessoryOrderService;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistAccessoryOrder;
import com.ruoyi.server.enums.AccessoryOrderStatus;
import com.ruoyi.server.mapper.DistAccessoryOrderMapper;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 订单主表 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
public class DistAccessoryOrderServiceImpl extends ServiceImpl<DistAccessoryOrderMapper, DistAccessoryOrder> implements IDistAccessoryOrderService {

    public boolean isCancelledStatus(Integer status) {
        return AccessoryOrderStatus.CANCELED.getCode().equals(status);
    }
}
