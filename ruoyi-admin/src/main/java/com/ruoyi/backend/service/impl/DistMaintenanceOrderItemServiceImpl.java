package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.mapper.DistMaintenanceOrderItemMapper;
import com.ruoyi.backend.service.IDistMaintenanceOrderItemService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 维保订单服务项明细 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
public class DistMaintenanceOrderItemServiceImpl extends ServiceImpl<DistMaintenanceOrderItemMapper, DistMaintenanceOrderItem> implements IDistMaintenanceOrderItemService {

    @Override
    public List<DistMaintenanceOrderItem> listByOrderId(Long orderId) {
        return list(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
            .eq(DistMaintenanceOrderItem::getOrderId, orderId)
            .orderByAsc(DistMaintenanceOrderItem::getId));
    }
}
