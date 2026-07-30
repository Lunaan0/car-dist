package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.ruoyi.backend.entity.domain.DistRescueService;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.RescueOrderCreateDTO;
import com.ruoyi.backend.entity.vo.AppRescueVO;
import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

import static com.ruoyi.backend.utils.AppIdentityProfileSupport.resolveContactName;
import static com.ruoyi.backend.utils.AppIdentityProfileSupport.resolveContactPhone;

/**
 * App 道路救援服务。
 *
 * <p>该 facade 只有一个实现和一个 Controller 调用方，直接作为 Spring Service 使用，避免无扩展价值的
 * 接口与 Impl 双层。对外仍只返回裁剪后的 VO，Controller 与前端契约均保持不变。</p>
 */
@Service
@RequiredArgsConstructor
public class AppRescueService {

    private final IDistUserService distUserService;
    private final IDistRescueServiceService distRescueServiceService;
    private final IDistRescueOrderService distRescueOrderService;
    private final IDistServiceTechnicianService distServiceTechnicianService;

    public List<AppRescueVO.ServiceItemVO> listServices() {
        return distRescueServiceService.listAll(null, "0").stream()
            .map(this::buildServiceItem)
            .collect(Collectors.toList());
    }

    public AppRescueVO.OrderCreateVO createOrder(Long distUserId, RescueOrderCreateDTO dto) {
        DistUser currentUser = distUserService.getRequiredAppUser(distUserId);
        DistRescueOrder order = distRescueOrderService.createAppOrder(
            currentUser.getId(),
            resolveContactName(currentUser, dto.getContactName()),
            resolveContactPhone(currentUser, dto.getContactPhone()),
            dto.getServiceId(),
            dto.getFaultDesc(),
            dto.getLongitude(),
            dto.getLatitude(),
            dto.getFullAddress()
        );
        return buildOrderCreate(order);
    }

    public List<AppRescueVO.OrderListItemVO> listOrders(Long distUserId) {
        distUserService.getRequiredAppUser(distUserId);
        return distRescueOrderService.listAppOrders(distUserId).stream()
            .map(this::buildOrderListItem)
            .collect(Collectors.toList());
    }

    public AppRescueVO.OrderDetailVO getOrderDetail(Long distUserId, Long orderId) {
        distUserService.getRequiredAppUser(distUserId);
        DistRescueOrder order = distRescueOrderService.getAppOrderDetail(distUserId, orderId);
        List<DistRescueOrderProgress> progressList = distRescueOrderService.listOrderProgress(order.getId());
        return buildOrderDetail(order, progressList);
    }

    public void cancelOrder(Long distUserId, Long orderId, String reason) {
        distUserService.getRequiredAppUser(distUserId);
        distRescueOrderService.cancelAppOrder(distUserId, orderId, reason);
    }

    private AppRescueVO.ServiceItemVO buildServiceItem(DistRescueService service) {
        return AppRescueVO.ServiceItemVO.builder()
            .id(service.getId())
            .serviceName(service.getServiceName())
            .serviceDesc(service.getServiceDesc())
            .icon(service.getIcon())
            .startPrice(service.getStartPrice())
            .unitPrice(service.getUnitPrice())
            .build();
    }

    private AppRescueVO.OrderCreateVO buildOrderCreate(DistRescueOrder order) {
        return AppRescueVO.OrderCreateVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .serviceId(order.getServiceId())
            .serviceName(order.getServiceName())
            .fullAddress(order.getFullAddress())
            .estimatedArrivalMin(order.getEstimatedArrivalMin())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .build();
    }

    private AppRescueVO.OrderListItemVO buildOrderListItem(DistRescueOrder order) {
        return AppRescueVO.OrderListItemVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .serviceId(order.getServiceId())
            .serviceName(order.getServiceName())
            .faultDesc(order.getFaultDesc())
            .fullAddress(order.getFullAddress())
            .createTime(order.getCreateTime())
            .estimatedArrivalMin(order.getEstimatedArrivalMin())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .reviewed("1".equals(order.getReviewed()))
            .review(buildReview(order))
            .build();
    }

    private AppRescueVO.OrderDetailVO buildOrderDetail(DistRescueOrder order,
                                                        List<DistRescueOrderProgress> progressList) {
        return AppRescueVO.OrderDetailVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .serviceId(order.getServiceId())
            .serviceName(order.getServiceName())
            .faultDesc(order.getFaultDesc())
            .longitude(order.getLongitude())
            .latitude(order.getLatitude())
            .fullAddress(order.getFullAddress())
            .contactName(order.getContactName())
            .contactPhone(order.getContactPhone())
            .technicianId(order.getTechnicianId())
            .technician(order.getTechnicianId() == null || "0".equals(order.getOrderStatus()) ? null
                : buildTechnician(distServiceTechnicianService.getById(order.getTechnicianId())))
            .distance(order.getDistance())
            .estimatedArrivalMin(order.getEstimatedArrivalMin())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .payStatus(order.getPayStatus())
            .cancelReason(order.getCancelReason())
            .finishTime(order.getFinishTime())
            .progressList(progressList.stream().map(this::buildProgressItem).collect(Collectors.toList()))
            .reviewed("1".equals(order.getReviewed()))
            .review(buildReview(order))
            .build();
    }

    private AppRescueVO.TechnicianVO buildTechnician(DistServiceTechnician technician) {
        if (technician == null) {
            return null;
        }
        return AppRescueVO.TechnicianVO.builder()
            .id(technician.getId())
            .name(technician.getName())
            .avatar(technician.getAvatar())
            .phone(technician.getPhone())
            .workYears(technician.getWorkYears())
            .rating(technician.getRating())
            .serviceCount(technician.getServiceCount())
            .build();
    }

    private AppRescueVO.ProgressVO buildProgressItem(DistRescueOrderProgress progress) {
        return AppRescueVO.ProgressVO.builder()
            .progressStatus(progress.getProgressStatus())
            .progressDesc(progress.getProgressDesc())
            .operatorName(progress.getOperatorName())
            .createTime(progress.getCreateTime())
            .build();
    }

    private ServiceOrderReviewVO buildReview(DistRescueOrder order) {
        return ServiceOrderReviewVO.fromOrder(
            AppServiceOrderReviewService.RESCUE,
            order.getId(),
            order.getReviewed(),
            order.getReviewDeleted(),
            order.getReviewScore(),
            order.getReviewContent(),
            order.getReviewTime());
    }
}
