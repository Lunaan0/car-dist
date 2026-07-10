package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 * 维保订单服务项明细 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistMaintenanceOrderItemService extends IService<DistMaintenanceOrderItem> {

    /**
     * 按订单查询服务项快照，供 App 详情页直接展示。
     */
    List<DistMaintenanceOrderItem> listByOrderId(Long orderId);
}
