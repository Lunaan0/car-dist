package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.entity.vo.AppMaintenanceVO;
import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianPerformanceVO;
import com.ruoyi.backend.enums.MaintenanceOrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.ruoyi.backend.utils.AppIdentityProfileSupport.resolveContactName;
import static com.ruoyi.backend.utils.AppIdentityProfileSupport.resolveContactPhone;

/**
 * App 上门维保服务。
 *
 * <p>该 facade 只有一个实现和一个 Controller 调用方，直接作为 Spring Service 使用，避免保留无扩展价值的
 * 接口与 Impl 双层。Controller 仍只负责协议转发，用户校验、默认值和 VO 组装均在此处理。</p>
 */
@Service
@RequiredArgsConstructor
public class AppMaintenanceService {

    private final IDistUserService distUserService;
    private final IDistMaintenanceServiceService distMaintenanceServiceService;
    private final IDistMaintenanceOrderService distMaintenanceOrderService;
    private final IDistServiceTechnicianService distServiceTechnicianService;
    private final MaintenanceAppointmentChangeService appointmentChangeService;

    public List<AppMaintenanceVO.ServiceItemVO> listServices() {
        return distMaintenanceServiceService.listEnabledServices().stream()
            .map(this::buildServiceItem)
            .collect(Collectors.toList());
    }

    public AppMaintenanceVO.OrderCreateVO createOrder(Long distUserId, MaintenanceOrderDTO dto) {
        DistUser currentUser = distUserService.getRequiredAppUser(distUserId);
        DistMaintenanceOrder order = distMaintenanceOrderService.createAppOrder(
            currentUser.getId(),
            resolveContactName(currentUser, dto.getContactName()),
            resolveContactPhone(currentUser, dto.getContactPhone()),
            dto
        );
        return buildOrderCreate(order);
    }

    public List<AppMaintenanceVO.OrderListItemVO> listOrders(Long distUserId) {
        distUserService.getRequiredAppUser(distUserId);
        List<DistMaintenanceOrder> orders = distMaintenanceOrderService.listAppOrders(distUserId);
        List<Long> orderIds = orders.stream().map(DistMaintenanceOrder::getId).toList();
        Map<Long, List<DistMaintenanceOrderItem>> itemMap = distMaintenanceOrderService.listOrderItems(orderIds);
        Map<Long, com.ruoyi.backend.entity.vo.MaintenanceAppointmentChangeVO> pendingMap =
            appointmentChangeService.mapPending(orderIds);
        return orders.stream()
            .map(order -> buildOrderListItem(order, itemMap.getOrDefault(order.getId(), List.of()),
                pendingMap.get(order.getId())))
            .collect(Collectors.toList());
    }

    public AppMaintenanceVO.OrderDetailVO getOrderDetail(Long distUserId, Long orderId) {
        distUserService.getRequiredAppUser(distUserId);
        DistMaintenanceOrder order = distMaintenanceOrderService.getAppOrderDetail(distUserId, orderId);
        List<DistMaintenanceOrderItem> items = distMaintenanceOrderService.listOrderItems(order.getId());
        return buildOrderDetail(order, items);
    }

    public void cancelOrder(Long distUserId, Long orderId, String reason) {
        distUserService.getRequiredAppUser(distUserId);
        distMaintenanceOrderService.cancelAppOrder(distUserId, orderId, reason);
    }

    public AppMaintenanceVO.AppointmentEligibilityVO getAppointmentEligibility(Long distUserId) {
        distUserService.getRequiredAppUser(distUserId);
        long unpaidOrderCount = distMaintenanceOrderService.countCompletedUnpaidByUserId(distUserId);
        return AppMaintenanceVO.AppointmentEligibilityVO.builder()
            .eligible(unpaidOrderCount == 0)
            .unpaidOrderCount(unpaidOrderCount)
            .build();
    }

    public AppMaintenanceVO.TechnicianVO getOrderTechnician(Long distUserId, Long orderId) {
        DistMaintenanceOrder order = distMaintenanceOrderService.getAppOrderDetail(distUserId, orderId);
        if (order.getTechnicianId() == null || !isTechnicianVisible(order.getOrderStatus())) {
            return null;
        }
        return buildTechnician(distServiceTechnicianService.getById(order.getTechnicianId()));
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

    private AppMaintenanceVO.OrderListItemVO buildOrderListItem(
        DistMaintenanceOrder order, List<DistMaintenanceOrderItem> items,
        com.ruoyi.backend.entity.vo.MaintenanceAppointmentChangeVO pending
    ) {
        return AppMaintenanceVO.OrderListItemVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .appointmentDate(order.getAppointmentDate())
            .appointmentTime(order.getAppointmentTime())
            .estimatedDuration(order.getEstimatedDuration())
            .serviceFee(order.getServiceFee())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .technicianId(order.getTechnicianId())
            .payStatus(order.getPayStatus())
            .reviewed("1".equals(order.getReviewed()))
            .review(buildReview(order))
            .items(items.stream().map(this::buildOrderItem).collect(Collectors.toList()))
            .pendingAppointmentChange(pending)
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
            .technician(order.getTechnicianId() == null || !isTechnicianVisible(order.getOrderStatus()) ? null
                : buildTechnician(distServiceTechnicianService.getById(order.getTechnicianId())))
            .estimatedDuration(order.getEstimatedDuration())
            .serviceFee(order.getServiceFee())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .payStatus(order.getPayStatus())
            .items(items.stream().map(this::buildOrderItem).collect(Collectors.toList()))
            .reviewed("1".equals(order.getReviewed()))
            .review(buildReview(order))
            .pendingAppointmentChange(appointmentChangeService.getPending(order.getId()))
            .appointmentChanges(appointmentChangeService.listForAdmin(order.getId()))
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

    private AppMaintenanceVO.TechnicianVO buildTechnician(DistServiceTechnician technician) {
        if (technician == null) {
            return null;
        }
        ServiceTechnicianPerformanceVO performance = technician.getId() == null ? null
            : distServiceTechnicianService.getLivePerformance(technician.getId());
        return AppMaintenanceVO.TechnicianVO.builder()
            .id(technician.getId())
            .name(technician.getName())
            .avatar(technician.getAvatar())
            .phone(technician.getPhone())
            .workYears(technician.getWorkYears())
            .rating(performance == null ? technician.getRating() : performance.getRating())
            .serviceCount(performance == null ? technician.getServiceCount() : performance.getServiceCount())
            .build();
    }

    /** 仅技师确认接单后的履约状态允许车主看到技师资料和联系电话。 */
    private boolean isTechnicianVisible(String orderStatus) {
        return MaintenanceOrderStatus.ACCEPTED.getCode().equals(orderStatus)
            || MaintenanceOrderStatus.SERVICING.getCode().equals(orderStatus)
            || MaintenanceOrderStatus.COMPLETED.getCode().equals(orderStatus);
    }

    private ServiceOrderReviewVO buildReview(DistMaintenanceOrder order) {
        return ServiceOrderReviewVO.fromOrder(
            IServiceOrderReviewService.ORDER_TYPE_MAINTENANCE,
            order.getId(),
            order.getReviewed(),
            order.getReviewDeleted(),
            order.getReviewScore(),
            order.getReviewContent(),
            order.getReviewTime());
    }
}
