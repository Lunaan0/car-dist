package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.baomidou.mybatisplus.extension.service.IService;

import java.math.BigDecimal;
import java.util.List;

/**
 * <p>
 * 救援订单 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistRescueOrderService extends IService<DistRescueOrder> {

    /**
     * App 端创建道路救援订单。
     */
    DistRescueOrder createAppOrder(Long distUserId,
                                   String contactName,
                                   String contactPhone,
                                   Long serviceId,
                                   String faultDesc,
                                   BigDecimal longitude,
                                   BigDecimal latitude,
                                   String fullAddress);

    /**
     * 查询当前 App 用户自己的救援订单。
     */
    List<DistRescueOrder> listAppOrders(Long distUserId);

    /**
     * 查询当前 App 用户自己的救援订单详情。
     */
    DistRescueOrder getAppOrderDetail(Long distUserId, Long orderId);

    long countPendingByUserId(Long userId);

    boolean isCancelledStatus(String status);

    String resolveStatusText(String status);
}
