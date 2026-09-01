package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.ruoyi.backend.entity.domain.DistRescueService;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.RescueOrderCreateDTO;
import com.ruoyi.backend.entity.vo.AppRescueVO;
import com.ruoyi.backend.entity.vo.AppMapDistanceVo;
import com.ruoyi.backend.entity.vo.ServiceTechnicianPerformanceVO;
import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;
import com.ruoyi.backend.enums.RescueOrderStatus;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.service.MapService;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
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

    /** 超过该时限的位置数据不能用于展示实时技师位置或预计到达时间。 */
    private static final Duration TRACKING_LOCATION_MAX_AGE = Duration.ofMinutes(3);
    /** 高德路线服务暂不可用时，用于提示用户的保守参考行驶速度。 */
    private static final double REFERENCE_RESCUE_SPEED_KM_PER_HOUR = 35D;
    private static final int MIN_REFERENCE_ARRIVAL_MINUTES = 3;

    private final IDistUserService distUserService;
    private final IDistRescueServiceService distRescueServiceService;
    private final IDistRescueOrderService distRescueOrderService;
    private final IDistServiceTechnicianService distServiceTechnicianService;
    private final RescueEmergencyContactConfigService rescueEmergencyContactConfigService;

    @Resource(name = "gaodeMapService")
    private MapService gaodeMapService;

    /**
     * 查询道路救援紧急联系号码。
     *
     * <p>仅透出可拨号的原始数字，号码展示格式由客户端按自身界面规则处理。</p>
     */
    public AppRescueVO.EmergencyContactVO getEmergencyContact() {
        return AppRescueVO.EmergencyContactVO.builder()
            .phoneNumber(rescueEmergencyContactConfigService.getEmergencyPhone())
            .build();
    }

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

    /**
     * 返回当前用户救援订单所分配技师的实时绩效。
     *
     * <p>该接口与订单详情分离，供地图高频轮询时使用，避免重复组装完整订单数据。</p>
     */
    public ServiceTechnicianPerformanceVO getTechnicianPerformance(Long distUserId, Long orderId) {
        distUserService.getRequiredAppUser(distUserId);
        DistRescueOrder order = distRescueOrderService.getAppOrderDetail(distUserId, orderId);
        if (order.getTechnicianId() == null || !isTechnicianVisible(order.getOrderStatus())) {
            return null;
        }
        return distServiceTechnicianService.getLivePerformance(order.getTechnicianId());
    }

    public void cancelOrder(Long distUserId, Long orderId, String reason) {
        distUserService.getRequiredAppUser(distUserId);
        distRescueOrderService.cancelAppOrder(distUserId, orderId, reason);
    }

    /**
     * 已接单后才向车主返回双方位置；ETA 每次按技师最近位置重新计算，避免复用待接单阶段的固定时长。
     */
    public AppRescueVO.TrackingVO getOrderTracking(Long distUserId, Long orderId,
                                                    BigDecimal currentUserLongitude, BigDecimal currentUserLatitude) {
        distUserService.getRequiredAppUser(distUserId);
        DistRescueOrder order = distRescueOrderService.getAppOrderDetail(distUserId, orderId);
        if (!isTrackingStatus(order.getOrderStatus()) || order.getTechnicianId() == null) {
            return null;
        }

        BigDecimal userLongitude = isValidLocation(currentUserLongitude, currentUserLatitude)
            ? currentUserLongitude : order.getLongitude();
        BigDecimal userLatitude = isValidLocation(currentUserLongitude, currentUserLatitude)
            ? currentUserLatitude : order.getLatitude();
        DistServiceTechnician technician = distServiceTechnicianService.getById(order.getTechnicianId());

        AppRescueVO.TrackingVO tracking = new AppRescueVO.TrackingVO();
        tracking.setUserLongitude(userLongitude);
        tracking.setUserLatitude(userLatitude);
        if (technician == null || !isFreshLocation(technician)
            || !isValidLocation(technician.getCurrentLongitude(), technician.getCurrentLatitude())) {
            return tracking;
        }

        tracking.setTechnicianLongitude(technician.getCurrentLongitude());
        tracking.setTechnicianLatitude(technician.getCurrentLatitude());
        tracking.setTechnicianLocationUpdateTime(technician.getLocationUpdateTime());
        if (!isValidLocation(userLongitude, userLatitude)) {
            return tracking;
        }

        try {
            AppMapDistanceVo distance = gaodeMapService.distance(
                    userCoordinate(technician.getCurrentLongitude(), technician.getCurrentLatitude()),
                    userCoordinate(userLongitude, userLatitude), 1)
                .stream().findFirst().orElse(null);
            if (distance != null) {
                tracking.setDistanceKilometers(distance.getDistanceKilometers());
                Integer arrivalMinutes = toArrivalMinutes(distance.getDurationSeconds());
                if (arrivalMinutes != null) {
                    tracking.setEstimatedArrivalMin(arrivalMinutes);
                    tracking.setEstimatedArrivalReference(false);
                    return tracking;
                }
            }
        } catch (ServiceException ignored) {
            // 地图服务暂不可用时仍返回双方最后位置，前端不展示无法证明的 ETA。
        }
        fillReferenceArrival(tracking, technician.getCurrentLongitude(), technician.getCurrentLatitude(),
            userLongitude, userLatitude);
        return tracking;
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
            .technicianId(order.getTechnicianId())
            .payStatus(order.getPayStatus())
            .reviewed("1".equals(order.getReviewed()))
            .review(buildReview(order))
            .build();
    }

    private AppRescueVO.OrderDetailVO buildOrderDetail(DistRescueOrder order,
                                                        List<DistRescueOrderProgress> progressList) {
        boolean showTechnician = order.getTechnicianId() != null && isTechnicianVisible(order.getOrderStatus());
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
            // technicianId 是原始派单状态，供客户端区分“待接单”和“待技师确认”；技师个人资料、
            // 距离和 ETA 仍只在技师实际确认后返回，避免待确认阶段提前暴露信息或启动定位。
            .technicianId(order.getTechnicianId())
            .technician(showTechnician
                ? buildTechnician(distServiceTechnicianService.getById(order.getTechnicianId())) : null)
            .distance(showTechnician ? order.getDistance() : null)
            .estimatedArrivalMin(showTechnician ? order.getEstimatedArrivalMin() : null)
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .createTime(order.getCreateTime())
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
        ServiceTechnicianPerformanceVO performance = technician.getId() == null ? null
            : distServiceTechnicianService.getLivePerformance(technician.getId());
        return AppRescueVO.TechnicianVO.builder()
            .id(technician.getId())
            .name(technician.getName())
            .avatar(technician.getAvatar())
            .phone(technician.getPhone())
            .workYears(technician.getWorkYears())
            .rating(performance == null ? technician.getRating() : performance.getRating())
            .serviceCount(performance == null ? technician.getServiceCount() : performance.getServiceCount())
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
            IServiceOrderReviewService.ORDER_TYPE_RESCUE,
            order.getId(),
            order.getReviewed(),
            order.getReviewDeleted(),
            order.getReviewScore(),
            order.getReviewContent(),
            order.getReviewTime());
    }

    private boolean isTrackingStatus(String orderStatus) {
        return RescueOrderStatus.ON_THE_WAY.getCode().equals(orderStatus)
            || RescueOrderStatus.RESCUING.getCode().equals(orderStatus);
    }

    private boolean isTechnicianVisible(String orderStatus) {
        return RescueOrderStatus.ON_THE_WAY.getCode().equals(orderStatus)
            || RescueOrderStatus.RESCUING.getCode().equals(orderStatus)
            || RescueOrderStatus.COMPLETED.getCode().equals(orderStatus);
    }

    private boolean isValidLocation(BigDecimal longitude, BigDecimal latitude) {
        return longitude != null && latitude != null
            && longitude.compareTo(BigDecimal.valueOf(-180)) >= 0 && longitude.compareTo(BigDecimal.valueOf(180)) <= 0
            && latitude.compareTo(BigDecimal.valueOf(-90)) >= 0 && latitude.compareTo(BigDecimal.valueOf(90)) <= 0
            // 道路救援服务区不应出现 0,0；该值只会造成跨洲路线和错误 ETA。
            && (longitude.compareTo(BigDecimal.ZERO) != 0 || latitude.compareTo(BigDecimal.ZERO) != 0);
    }

    /**
     * 驾车路径服务无结果时，按两点直线距离和保守平均时速给出参考到达时间。
     * 该结果明确标记为参考值，前端不得将其展示为导航服务承诺。
     */
    private void fillReferenceArrival(AppRescueVO.TrackingVO tracking,
                                      BigDecimal technicianLongitude, BigDecimal technicianLatitude,
                                      BigDecimal userLongitude, BigDecimal userLatitude) {
        BigDecimal distanceKilometers = tracking.getDistanceKilometers();
        if (distanceKilometers == null) {
            distanceKilometers = straightDistanceKilometers(
                technicianLongitude, technicianLatitude, userLongitude, userLatitude);
            tracking.setDistanceKilometers(distanceKilometers);
        }
        int arrivalMinutes = Math.max(MIN_REFERENCE_ARRIVAL_MINUTES,
            (int) Math.ceil(distanceKilometers.doubleValue() / REFERENCE_RESCUE_SPEED_KM_PER_HOUR * 60));
        tracking.setEstimatedArrivalMin(arrivalMinutes);
        tracking.setEstimatedArrivalReference(true);
    }

    /** 使用 Haversine 公式计算两点直线距离，仅用于路线服务不可用时的 ETA 兜底。 */
    private BigDecimal straightDistanceKilometers(BigDecimal startLongitude, BigDecimal startLatitude,
                                                  BigDecimal endLongitude, BigDecimal endLatitude) {
        double latitudeDelta = Math.toRadians(endLatitude.doubleValue() - startLatitude.doubleValue());
        double longitudeDelta = Math.toRadians(endLongitude.doubleValue() - startLongitude.doubleValue());
        double startLatitudeRadians = Math.toRadians(startLatitude.doubleValue());
        double endLatitudeRadians = Math.toRadians(endLatitude.doubleValue());
        double haversine = Math.sin(latitudeDelta / 2) * Math.sin(latitudeDelta / 2)
            + Math.cos(startLatitudeRadians) * Math.cos(endLatitudeRadians)
            * Math.sin(longitudeDelta / 2) * Math.sin(longitudeDelta / 2);
        double distance = 2 * 6371D * Math.asin(Math.sqrt(haversine));
        return BigDecimal.valueOf(distance).setScale(1, RoundingMode.HALF_UP);
    }

    private boolean isFreshLocation(DistServiceTechnician technician) {
        LocalDateTime updateTime = technician.getLocationUpdateTime();
        return updateTime != null && !updateTime.isBefore(LocalDateTime.now().minus(TRACKING_LOCATION_MAX_AGE));
    }

    private String userCoordinate(BigDecimal longitude, BigDecimal latitude) {
        return longitude.stripTrailingZeros().toPlainString() + "," + latitude.stripTrailingZeros().toPlainString();
    }

    private Integer toArrivalMinutes(String durationSeconds) {
        try {
            long seconds = Long.parseLong(durationSeconds);
            return seconds <= 0 ? null : Math.toIntExact((seconds + 59) / 60);
        } catch (NumberFormatException | ArithmeticException ignored) {
            return null;
        }
    }
}
