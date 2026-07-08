package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 上门维保预约订单 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistMaintenanceOrderService extends IService<DistMaintenanceOrder> {

    long countPendingByUserId(Long userId);

    boolean isCancelledStatus(String status);

    String resolveStatusText(String status);
}
