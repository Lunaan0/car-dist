package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.mapper.DistMaintenanceOrderItemMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 维保订单服务项明细服务。
 *
 * <p>当前只有一个实现且没有替代策略，直接承载通用持久化和按订单查询能力，
 * 避免为单一实现保留空泛的接口与 Impl 双层。</p>
 */
@Service
public class DistMaintenanceOrderItemService
    extends ServiceImpl<DistMaintenanceOrderItemMapper, DistMaintenanceOrderItem> {

    /**
     * 按订单查询服务项快照，供 App 详情页直接展示。
     */
    public List<DistMaintenanceOrderItem> listByOrderId(Long orderId) {
        return list(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
            .eq(DistMaintenanceOrderItem::getOrderId, orderId)
            .orderByAsc(DistMaintenanceOrderItem::getId));
    }
}
