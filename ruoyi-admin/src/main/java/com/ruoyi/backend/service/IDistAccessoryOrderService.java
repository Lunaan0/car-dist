package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 订单主表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistAccessoryOrderService extends IService<DistAccessoryOrder> {

    long countPendingByUserId(Long userId);

    boolean isCancelledStatus(Integer status);

    String resolveStatusText(Integer status);
}
