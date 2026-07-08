package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 救援订单 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistRescueOrderService extends IService<DistRescueOrder> {

    long countPendingByUserId(Long userId);

    boolean isCancelledStatus(String status);

    String resolveStatusText(String status);
}
