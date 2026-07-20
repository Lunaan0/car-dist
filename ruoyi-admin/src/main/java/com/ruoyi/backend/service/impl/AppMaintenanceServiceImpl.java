package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.entity.vo.AppMaintenanceVO;
import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;
import com.ruoyi.backend.service.AppMaintenanceService;
import com.ruoyi.backend.service.AppServiceOrderReviewService;
import com.ruoyi.backend.service.IDistMaintenanceOrderItemService;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistMaintenanceServiceService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.sql.Timestamp;
import java.util.stream.Collectors;

/**
 * App 上门维保服务实现。
 * 返回结构只保留前端需要的原始业务字段，避免把展示层文案和状态格式化规则固化在服务层。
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
        List<DistMaintenanceOrder> orders = distMaintenanceOrderService.listAppOrders(distUserId);
        return orders.stream()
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
     * App 侧接口全部依赖登录用户，这里统一收口后 controller 就不需要重复做用户有效性校验。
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
     * 联系人姓名允许前端不传，不传时优先取实名，其次取用户名，保证工单里始终存在可识别联系人。
     */
    private String resolveContactName(DistUser currentUser, String explicitName) {
        if (StringUtils.hasText(explicitName)) {
            return explicitName.trim();
        }
        if (currentUser != null && StringUtils.hasText(currentUser.getRealName())) {
            return currentUser.getRealName().trim();
        }
        if (currentUser != null && StringUtils.hasText(currentUser.getUsername())) {
            return currentUser.getUsername().trim();
        }
        return null;
    }

    /**
     * 联系电话同样允许前端不传，服务层统一兜底取当前登录用户手机号。
     */
    private String resolveContactPhone(DistUser currentUser, String explicitPhone) {
        if (StringUtils.hasText(explicitPhone)) {
            return explicitPhone.trim();
        }
        if (currentUser != null && StringUtils.hasText(currentUser.getPhone())) {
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
            .reviewed(isReviewed(order))
            .review(toReview(order))
            .build();
    }

    private AppMaintenanceVO.OrderDetailVO buildOrderDetail(DistMaintenanceOrder order,
                                                            List<DistMaintenanceOrderItem> items) {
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
            .reviewed(isReviewed(order))
            .review(toReview(order))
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

    /**
     * 订单列表查询已带回评价列，这里直接组装，避免为每条订单重复访问数据库。
     */
    private boolean isReviewed(DistMaintenanceOrder order) {
        return "1".equals(order.getReviewed());
    }

    private ServiceOrderReviewVO toReview(DistMaintenanceOrder order) {
        if (!isReviewed(order) || "1".equals(order.getReviewDeleted())) {
            return null;
        }
        ServiceOrderReviewVO review = new ServiceOrderReviewVO();
        review.setId(order.getId());
        review.setOrderType(AppServiceOrderReviewService.MAINTENANCE);
        review.setOrderId(order.getId());
        review.setScore(order.getReviewScore());
        review.setContent(order.getReviewContent());
        review.setCreateTime(order.getReviewTime() == null ? null : Timestamp.valueOf(order.getReviewTime()));
        return review;
    }
}
