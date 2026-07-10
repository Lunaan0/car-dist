package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.entity.vo.AppMaintenanceVO;
import com.ruoyi.backend.service.AppMaintenanceService;
import com.ruoyi.backend.service.IDistMaintenanceOrderItemService;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistMaintenanceServiceService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * App 上门维保服务实现。
 * 这里只返回原始业务字段，不再派生金额文案、时长文案、状态文案，避免把展示层规则固化到后端。
 */
@Service
@RequiredArgsConstructor
public class AppMaintenanceServiceImpl implements AppMaintenanceService {

    private final IDistUserService distUserService;
    private final IDistMaintenanceServiceService distMaintenanceServiceService;
    private final IDistMaintenanceOrderService distMaintenanceOrderService;
    private final IDistMaintenanceOrderItemService distMaintenanceOrderItemService;

    @Override
    public List<AppMaintenanceVO.ServiceItemVO> listServices() {
        return distMaintenanceServiceService.listEnabledServices().stream()
            .map(this::buildServiceItem)
            .collect(Collectors.toList());
    }

    @Override
    public AppMaintenanceVO.OrderCreateVO createOrder(Long distUserId, MaintenanceOrderDTO dto) {
        DistUser currentUser = requireCurrentUser(distUserId);
        DistMaintenanceOrder order = distMaintenanceOrderService.createAppOrder(
            currentUser.getId(),
            resolveContactName(currentUser, dto.getContactName()),
            resolveContactPhone(currentUser, dto.getContactPhone()),
            dto
        );
        return buildOrderCreate(order);
    }

    @Override
    public List<AppMaintenanceVO.OrderListItemVO> listOrders(Long distUserId) {
        requireCurrentUser(distUserId);
        return distMaintenanceOrderService.listAppOrders(distUserId).stream()
            .map(this::buildOrderListItem)
            .collect(Collectors.toList());
    }

    @Override
    public AppMaintenanceVO.OrderDetailVO getOrderDetail(Long distUserId, Long orderId) {
        requireCurrentUser(distUserId);
        DistMaintenanceOrder order = distMaintenanceOrderService.getAppOrderDetail(distUserId, orderId);
        List<DistMaintenanceOrderItem> items = distMaintenanceOrderItemService.listByOrderId(order.getId());
        return buildOrderDetail(order, items);
    }

    /**
     * App 端维保接口都依赖登录用户。
     * 统一收口到 service 后，controller 不需要重复写用户存在性校验。
     */
    private DistUser requireCurrentUser(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            throw new ServiceException("当前用户不存在");
        }
        return user;
    }

    /**
     * 联系人姓名允许前端不传。
     * 不传时优先取实名，其次取用户名，保证工单中始终存在可识别联系人。
     */
    private String resolveContactName(DistUser currentUser, String explicitName) {
        if (org.springframework.util.StringUtils.hasText(explicitName)) {
            return explicitName.trim();
        }
        if (currentUser != null && org.springframework.util.StringUtils.hasText(currentUser.getRealName())) {
            return currentUser.getRealName().trim();
        }
        if (currentUser != null && org.springframework.util.StringUtils.hasText(currentUser.getUsername())) {
            return currentUser.getUsername().trim();
        }
        return null;
    }

    /**
     * 联系电话同样允许前端不传，服务层统一兜底取当前登录用户手机号。
     */
    private String resolveContactPhone(DistUser currentUser, String explicitPhone) {
        if (org.springframework.util.StringUtils.hasText(explicitPhone)) {
            return explicitPhone.trim();
        }
        if (currentUser != null && org.springframework.util.StringUtils.hasText(currentUser.getPhone())) {
            return currentUser.getPhone().trim();
        }
        return null;
    }

    private AppMaintenanceVO.ServiceItemVO buildServiceItem(DistMaintenanceService service) {
        return AppMaintenanceVO.ServiceItemVO.builder()
            .id(service.getId())
            .serviceName(service.getServiceName())
            .serviceDesc(service.getServiceDesc())
            .price(service.getPrice())
            .estimatedDuration(service.getEstimatedDuration())
            .build();
    }

    private AppMaintenanceVO.OrderCreateVO buildOrderCreate(DistMaintenanceOrder order) {
        return AppMaintenanceVO.OrderCreateVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .appointmentDate(order.getAppointmentDate())
            .appointmentTime(order.getAppointmentTime())
            .estimatedDuration(order.getEstimatedDuration())
            .serviceFee(order.getServiceFee())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .payStatus(order.getPayStatus())
            .build();
    }

    private AppMaintenanceVO.OrderListItemVO buildOrderListItem(DistMaintenanceOrder order) {
        return AppMaintenanceVO.OrderListItemVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .appointmentDate(order.getAppointmentDate())
            .appointmentTime(order.getAppointmentTime())
            .estimatedDuration(order.getEstimatedDuration())
            .serviceFee(order.getServiceFee())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .payStatus(order.getPayStatus())
            .build();
    }

    private AppMaintenanceVO.OrderDetailVO buildOrderDetail(DistMaintenanceOrder order, List<DistMaintenanceOrderItem> items) {
        return AppMaintenanceVO.OrderDetailVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .contactName(order.getContactName())
            .contactPhone(order.getContactPhone())
            .fullAddress(order.getFullAddress())
            .appointmentDate(order.getAppointmentDate())
            .appointmentTime(order.getAppointmentTime())
            .technicianId(order.getTechnicianId())
            .estimatedDuration(order.getEstimatedDuration())
            .serviceFee(order.getServiceFee())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .payStatus(order.getPayStatus())
            .items(items.stream().map(this::buildOrderItem).collect(Collectors.toList()))
            .build();
    }

    private AppMaintenanceVO.OrderItemVO buildOrderItem(DistMaintenanceOrderItem item) {
        return AppMaintenanceVO.OrderItemVO.builder()
            .serviceId(item.getServiceId())
            .serviceName(item.getServiceName())
            .serviceDesc(item.getServiceDesc())
            .price(item.getPrice())
            .quantity(item.getQuantity())
            .estimatedDuration(item.getEstimatedDuration())
            .subtotal(item.getSubtotal())
            .build();
    }
}
