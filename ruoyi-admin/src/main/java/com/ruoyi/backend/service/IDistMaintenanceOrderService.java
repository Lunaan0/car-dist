package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;

import java.util.List;

/**
 * <p>
 * 上门维保预约订单 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistMaintenanceOrderService extends IService<DistMaintenanceOrder> {

    /**
     * App 端创建上门维保订单。
     * 联系人信息允许由控制层先兜底为当前用户信息，再交给服务层做最终校验与落库。
     */
    DistMaintenanceOrder createAppOrder(Long distUserId, String contactName, String contactPhone, MaintenanceOrderDTO dto);

    /**
     * 查询当前 App 用户自己的维保订单。
     */
    List<DistMaintenanceOrder> listAppOrders(Long distUserId);

    /**
     * 查询当前 App 用户自己的维保订单详情。
     */
    DistMaintenanceOrder getAppOrderDetail(Long distUserId, Long orderId);

    long countPendingByUserId(Long userId);

    boolean isCancelledStatus(String status);

    String resolveStatusText(String status);
}
