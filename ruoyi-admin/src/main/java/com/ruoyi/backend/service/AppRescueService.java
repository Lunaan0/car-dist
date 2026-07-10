package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.RescueOrderCreateDTO;
import com.ruoyi.backend.entity.vo.AppRescueVO;

import java.util.List;

/**
 * App 道路救援服务。
 * 对外只暴露裁剪后的 VO，避免 controller 直接处理实体或展示逻辑。
 */
public interface AppRescueService {

    List<AppRescueVO.ServiceItemVO> listServices();

    AppRescueVO.OrderCreateVO createOrder(Long distUserId, RescueOrderCreateDTO dto);

    List<AppRescueVO.OrderListItemVO> listOrders(Long distUserId);

    AppRescueVO.OrderDetailVO getOrderDetail(Long distUserId, Long orderId);
}
