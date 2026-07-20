package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.ruoyi.backend.entity.domain.DistRescueService;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.RescueOrderCreateDTO;
import com.ruoyi.backend.entity.vo.AppRescueVO;
import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;
import com.ruoyi.backend.service.AppRescueService;
import com.ruoyi.backend.service.AppServiceOrderReviewService;
import com.ruoyi.backend.service.IDistRescueOrderProgressService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.IDistRescueServiceService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.sql.Timestamp;
import java.util.stream.Collectors;

/**
 * App 道路救援服务实现。
 * 返回结构只保留页面需要的原始字段，不在这里追加展示层文案，避免 controller 和 service 混入 UI 规则。
 */
@Service
@RequiredArgsConstructor
public class AppRescueServiceImpl implements AppRescueService {

    private final IDistUserService distUserService;
    private final IDistRescueServiceService distRescueServiceService;
    private final IDistRescueOrderService distRescueOrderService;
    private final IDistRescueOrderProgressService distRescueOrderProgressService;

    @Override
    public List<AppRescueVO.ServiceItemVO> listServices() {
        return distRescueServiceService.listAll(null, "0").stream()
            .map(this::buildServiceItem)
            .collect(Collectors.toList());
    }

    @Override
    public AppRescueVO.OrderCreateVO createOrder(Long distUserId, RescueOrderCreateDTO dto) {
        DistUser currentUser = requireCurrentUser(distUserId);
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

    @Override
    public List<AppRescueVO.OrderListItemVO> listOrders(Long distUserId) {
        requireCurrentUser(distUserId);
        List<DistRescueOrder> orders = distRescueOrderService.listAppOrders(distUserId);
        return orders.stream()
            .map(this::buildOrderListItem)
            .collect(Collectors.toList());
    }

    @Override
    public AppRescueVO.OrderDetailVO getOrderDetail(Long distUserId, Long orderId) {
        requireCurrentUser(distUserId);
        DistRescueOrder order = distRescueOrderService.getAppOrderDetail(distUserId, orderId);
        List<DistRescueOrderProgress> progressList = distRescueOrderProgressService.listByOrderId(order.getId());
        return buildOrderDetail(order, progressList);
    }

    /**
     * 救援接口同样依赖当前登录用户，统一在 service 层校验。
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
     * 救援联系人允许前端不传，优先使用实名，其次退回用户名。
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
     * 前端不传联系电话时，统一兜底使用当前登录 App 用户手机号。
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
            .reviewed(isReviewed(order))
            .review(toReview(order))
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
            .distance(order.getDistance())
            .estimatedArrivalMin(order.getEstimatedArrivalMin())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .cancelReason(order.getCancelReason())
            .finishTime(order.getFinishTime())
            .progressList(progressList.stream().map(this::buildProgressItem).collect(Collectors.toList()))
            .reviewed(isReviewed(order))
            .review(toReview(order))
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

    /**
     * 订单查询已包含评价字段，直接转换以避免订单列表产生额外评价查询。
     */
    private boolean isReviewed(DistRescueOrder order) {
        return "1".equals(order.getReviewed());
    }

    private ServiceOrderReviewVO toReview(DistRescueOrder order) {
        if (!isReviewed(order) || "1".equals(order.getReviewDeleted())) {
            return null;
        }
        ServiceOrderReviewVO review = new ServiceOrderReviewVO();
        review.setId(order.getId());
        review.setOrderType(AppServiceOrderReviewService.RESCUE);
        review.setOrderId(order.getId());
        review.setScore(order.getReviewScore());
        review.setContent(order.getReviewContent());
        review.setCreateTime(order.getReviewTime() == null ? null : Timestamp.valueOf(order.getReviewTime()));
        return review;
    }
}
