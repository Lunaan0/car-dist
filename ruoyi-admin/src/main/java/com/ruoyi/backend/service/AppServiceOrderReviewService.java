package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.ServiceOrderReviewCreateDTO;
import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;

/**
 * App 端服务订单评价。
 *
 * <p>评价数据与具体订单同表存储，接口层仍通过订单类型复用统一的评价入口。</p>
 */
public interface AppServiceOrderReviewService {

    String MAINTENANCE = "MAINTENANCE";
    String RESCUE = "RESCUE";

    ServiceOrderReviewVO create(String orderType, Long userId, Long orderId, ServiceOrderReviewCreateDTO dto);

    ServiceOrderReviewVO get(String orderType, Long userId, Long orderId);
}
