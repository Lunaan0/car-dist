package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.entity.vo.AppMaintenanceVO;

import java.util.List;

/**
 * App 上门维保服务。
 * controller 只负责收参与转发，当前用户校验、默认值兜底、VO 组装统一放在这里处理。
 */
public interface AppMaintenanceService {

    List<AppMaintenanceVO.ServiceItemVO> listServices();

    AppMaintenanceVO.OrderCreateVO createOrder(Long distUserId, MaintenanceOrderDTO dto);

    List<AppMaintenanceVO.OrderListItemVO> listOrders(Long distUserId);

    AppMaintenanceVO.OrderDetailVO getOrderDetail(Long distUserId, Long orderId);
}
