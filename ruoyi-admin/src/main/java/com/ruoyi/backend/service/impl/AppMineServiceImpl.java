package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.vo.AppMineVO;
import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.service.AppMineService;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.ICarOrderInfoService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.IDistReferralRecordService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.service.IDistUserRoleService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * "我的"页面聚合服务实现
 */
@Service
@RequiredArgsConstructor
public class AppMineServiceImpl implements AppMineService {

    private static final long DEFAULT_SINGLE_TOTAL_CENTS = 500_000L;
    private static final long DEFAULT_ORDER_PAY_CENTS = 200_000L;
    private static final long DEFAULT_DELIVERY_SUPPLEMENT_CENTS = 300_000L;
    private static final long DEFAULT_STORE_REFERRAL_BONUS_CENTS = 1_000_000L;
    private static final long DEFAULT_MANAGER_BONUS_CENTS = 100_000L;
    private static final int DEFAULT_MILESTONE_TARGET = 10;
    private static final String REFERRAL_TYPE_CAR = "car";
    private static final String REFERRAL_TYPE_STORE = "store";
    private static final String STATUS_CANCELLED = "cancelled";

    private final IDistUserService distUserService;
    private final ICarOrderService carOrderService;
    private final ICarOrderInfoService carOrderInfoService;
    private final ICarVariantService carVariantService;
    private final ICarModelService carModelService;
    private final IDistReferralRewardService distReferralRewardService;
    private final IDistReferralRecordService distReferralRecordService;
    private final IDistUserRoleService distUserRoleService;

    @Override
    public AppMineVO getMineInfo(Long distUserId) {
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return null;
        }

        DistUserRole userRole = distUserRoleService.getById(distUserId);
        DistReferralReward referralReward = distReferralRewardService.getById(distUserId);
        List<DistReferralRecord> referralRecords = listReferralRecords(distUserId);
        VehicleContext vehicleContext = buildVehicleContext(distUserId);

        return AppMineVO.builder()
            .userCard(buildUserCard(user))
            .orderTracking(buildOrderTracking(vehicleContext))
            .alerts(buildAlerts(vehicleContext))
            .referralProgress(buildReferralProgress(referralReward, referralRecords))
            .marketingManagerCard(buildMarketingManagerCard(userRole, referralReward))
            .storeContractCard(buildStoreContractCard(userRole))
//            .quickActions(buildQuickActions())
            .build();
    }

    private AppMineVO.UserCardVO buildUserCard(DistUser user) {
        return AppMineVO.UserCardVO.builder()
            .id(user.getId())
            .username(user.getUsername())
            .avatar(user.getAvatar())
            .phone(StringUtils.hide(user.getPhone(), 3, 7))
            .roleType(user.getRoleType() != null ? user.getRoleType().getCode() : "")
            .roleText(resolveRoleText(user.getRoleType() != null ? user.getRoleType().getCode() : ""))
            .promotionCode(user.getPromotionCode())
            .build();
    }

    private VehicleContext buildVehicleContext(Long distUserId) {
        LambdaQueryWrapper<CarOrder> orderQuery = new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getUserId, distUserId)
            .eq(CarOrder::getOrderType, "new_car")
            .ne(CarOrder::getOrderStatus, STATUS_CANCELLED)
            .orderByDesc(CarOrder::getId)
            .last("limit 1");
        CarOrder order = carOrderService.getOne(orderQuery, false);
        if (order == null) {
            return VehicleContext.empty();
        }

        CarOrderInfo orderInfo = carOrderInfoService.getById(order.getId());
        if (orderInfo == null) {
            return VehicleContext.of(order, null, null, null);
        }

        CarVariant variant = orderInfo.getVariantId() != null ? carVariantService.getById(orderInfo.getVariantId()) : null;
        CarModel model = variant != null && variant.getModelId() != null ? carModelService.getById(variant.getModelId()) : null;
        return VehicleContext.of(order, orderInfo, variant, model);
    }

    private AppMineVO.OrderTrackingVO buildOrderTracking(VehicleContext context) {
        if (!context.hasOrder()) {
            return AppMineVO.OrderTrackingVO.builder()
                .build();
        }

        CarOrder order = context.getOrder();
        CarOrderInfo orderInfo = context.getOrderInfo();
        CarVariant variant = context.getVariant();
        CarModel model = context.getModel();

        return AppMineVO.OrderTrackingVO.builder()
            .orderId(order.getId())
            .orderNo(order.getOrderNo())
            .modelName(model != null ? model.getName() : "")
            .variantName(variant != null ? variant.getName() : "")
            .imagePath(model != null ? model.getImagePath() : "")
            .currentStep(resolveStepText(orderInfo != null ? orderInfo.getCurrentStep() : null))
            .estimatedFinishDays(orderInfo != null ? orderInfo.getEstimatedFinishDays() : null)
            .followerName(orderInfo != null ? orderInfo.getFollowerName() : "")
            .paymentType(order.getPaymentType().getValue())
            .orderStatus(order.getOrderStatus().getMessage())
            .build();
    }

    private AppMineVO.AlertsVO buildAlerts(VehicleContext context) {
        CarOrderInfo orderInfo = context.getOrderInfo();
        if (orderInfo == null) {
            return AppMineVO.AlertsVO.builder().build();
        }
        return AppMineVO.AlertsVO.builder()
            .nextPaymentDate(orderInfo.getNextPaymentDate())
            .maintenanceRemainingKm(orderInfo.getMaintenanceRemainingKm())
            .insuranceExpireDays(orderInfo.getInsuranceExpireDays())
            .build();
    }

    private AppMineVO.ReferralProgressVO buildReferralProgress(DistReferralReward reward,
                                                               List<DistReferralRecord> referralRecords) {
        long singleTotalCents = valueOrDefault(reward != null ? reward.getSingleTotalCents() : null, DEFAULT_SINGLE_TOTAL_CENTS);
        long orderPayCents = valueOrDefault(reward != null ? reward.getOrderPayCents() : null, DEFAULT_ORDER_PAY_CENTS);
        long deliverySupplement = valueOrDefault(reward != null ? reward.getDeliverySupplement() : null, DEFAULT_DELIVERY_SUPPLEMENT_CENTS);
        long storeReferralBonus = valueOrDefault(reward != null ? reward.getStoreReferralBonus() : null, DEFAULT_STORE_REFERRAL_BONUS_CENTS);
        long managerBonusCents = valueOrDefault(reward != null ? reward.getManagerBonusCents() : null, DEFAULT_MANAGER_BONUS_CENTS);

        int carReferralCnt = firstNonNull(
            reward != null ? reward.getCarReferralCnt() : null,
            countCarReferrals(referralRecords),
            0
        );
        int carDeliveredCnt = firstNonNull(
            reward != null ? reward.getCarDeliveredCnt() : null,
            countDeliveredCars(referralRecords),
            0
        );
        int storeReferredCnt = firstNonNull(
            reward != null ? reward.getStoreReferredCnt() : null,
            countSignedStores(referralRecords),
            0
        );
        int milestoneTarget = firstNonNull(
            reward != null ? reward.getMilestoneTarget() : null,
            DEFAULT_MILESTONE_TARGET
        );
        int progressCurrentCount = carDeliveredCnt;
        int progressPercent = milestoneTarget <= 0 ? 0 : Math.min(100, progressCurrentCount * 100 / milestoneTarget);
        int remainingCount = Math.max(milestoneTarget - progressCurrentCount, 0);
        long totalIncomeCents = valueOrDefault(reward != null ? reward.getTotalIncomeCents() : null, 0L);
        long availableIncomeCents = valueOrDefault(reward != null ? reward.getAvailableIncomeCents() : null, 0L);

        return AppMineVO.ReferralProgressVO.builder()
            .carReferralCnt(carReferralCnt)
            .carDeliveredCnt(carDeliveredCnt)
            .storeReferredCnt(storeReferredCnt)
            .milestoneTarget(milestoneTarget)
            .progressCurrentCount(progressCurrentCount)
            .progressPercent(progressPercent)
            .progressText("已推了" + progressCurrentCount + "台，差" + remainingCount + "台可得整车一辆")
            .milestoneText(milestoneTarget + "台=整车")
            .totalIncomeCents(totalIncomeCents)
            .availableIncomeCents(availableIncomeCents)
            .totalIncomeText(formatCurrency(totalIncomeCents))
            .availableIncomeText(formatCurrency(availableIncomeCents))
            .singleTotalCents(singleTotalCents)
            .orderPayCents(orderPayCents)
            .deliverySupplement(deliverySupplement)
            .storeReferralBonus(storeReferralBonus)
            .managerBonusCents(managerBonusCents)
            .singleRewardText("推车赚 " + formatCurrency(singleTotalCents))
            .orderRewardText("下单到账 " + formatCurrency(orderPayCents))
            .deliveryRewardText("提车补发 " + formatCurrency(deliverySupplement))
            .storeRewardText("推门店赚 " + formatCurrency(storeReferralBonus))
            .managerBonusText("管理奖 " + formatCurrency(managerBonusCents) + "/人")
            .build();
    }

    private AppMineVO.MarketingManagerCardVO buildMarketingManagerCard(DistUserRole userRole,
                                                                       DistReferralReward reward) {
        int isMarketingMgr = userRole != null && Boolean.TRUE.equals(userRole.getIsMarketingMgr()) ? 1 : 0;
        String mgrStatus = userRole != null ? defaultString(userRole.getMgrStatus()) : "not_started";
        int mgrOrderCount = userRole != null && userRole.getMgrOrderCount() != null ? userRole.getMgrOrderCount() : 0;
        int mgrTargetCount = userRole != null && userRole.getMgrTargetCount() != null ? userRole.getMgrTargetCount() : 3;
        int contractSigned = userRole != null && Boolean.TRUE.equals(userRole.getContractSigned()) ? 1 : 0;
        long managerBonusCents = valueOrDefault(reward != null ? reward.getManagerBonusCents() : null, DEFAULT_MANAGER_BONUS_CENTS);
        int remainingCount = Math.max(mgrTargetCount - mgrOrderCount, 0);

        return AppMineVO.MarketingManagerCardVO.builder()
            .isMarketingMgr(isMarketingMgr)
            .mgrStatus(mgrStatus)
            .mgrOrderCount(mgrOrderCount)
            .mgrTargetCount(mgrTargetCount)
            .contractSigned(contractSigned)
            .statusText(resolveManagerStatusText(mgrStatus, mgrOrderCount, mgrTargetCount, contractSigned))
            .progressText(remainingCount == 0
                ? "已有" + mgrOrderCount + "单达标，签劳务合同后正式生效"
                : "达标：" + mgrOrderCount + "单")
            .managerBonusCents(managerBonusCents)
            .managerBonusText(formatCurrency(managerBonusCents) + "/人")
            .actionText(resolveManagerActionText(mgrStatus, mgrOrderCount, mgrTargetCount))
            .build();
    }

        private AppMineVO.StoreContractCardVO buildStoreContractCard(DistUserRole userRole) {
        String ownerType = userRole != null ? defaultString(userRole.getOwnerType().getMessage()) : "";
        int contractSigned = userRole != null && Boolean.TRUE.equals(userRole.getContractSigned()) ? 1 : 0;
        String mgrContractNo = userRole != null ? userRole.getMgrContractNo() : "";
        String mgrContractUrl = userRole != null ? userRole.getMgrContractUrl() : "";

        return AppMineVO.StoreContractCardVO.builder()
            .ownerType(ownerType)
            .contractSigned(contractSigned)
            .mgrContractNo(mgrContractNo)
            .mgrContractUrl(mgrContractUrl)
            .statusText(contractSigned == 1 ? "已签约" : "待签约")
            .actionText(contractSigned == 1 ? "去查看" : "去签署")
            .build();
    }

//    private List<AppMineVO.QuickActionVO> buildQuickActions() {
//        return Arrays.asList(
//            AppMineVO.QuickActionVO.builder().code("myCars").title("已购爱车").enabled(true).badge("").build(),
//            AppMineVO.QuickActionVO.builder().code("notificationSettings").title("提醒设置").enabled(true).badge("AI帮理").build(),
//            AppMineVO.QuickActionVO.builder().code("monthlyDeduction").title("月供抵扣").enabled(true).badge("").build(),
//            AppMineVO.QuickActionVO.builder().code("archiveCenter").title("档案中心").enabled(true).badge("").build()
//        );
//    }

    private List<DistReferralRecord> listReferralRecords(Long distUserId) {
        LambdaQueryWrapper<DistReferralRecord> wrapper = new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, distUserId)
            .orderByDesc(DistReferralRecord::getId);
        List<DistReferralRecord> records = distReferralRecordService.list(wrapper);
        return records != null ? records : Collections.emptyList();
    }

    private int countCarReferrals(List<DistReferralRecord> records) {
        return (int) records.stream()
            .filter(record -> REFERRAL_TYPE_CAR.equals(record.getReferralType()))
            .filter(record -> !STATUS_CANCELLED.equals(record.getStatus()))
            .count();
    }

    private int countDeliveredCars(List<DistReferralRecord> records) {
        return (int) records.stream()
            .filter(record -> REFERRAL_TYPE_CAR.equals(record.getReferralType()))
            .filter(record -> Arrays.asList("delivered", "completed").contains(record.getStatus()))
            .count();
    }

    private int countSignedStores(List<DistReferralRecord> records) {
        return (int) records.stream()
            .filter(record -> REFERRAL_TYPE_STORE.equals(record.getReferralType()))
            .filter(record -> Integer.valueOf(1).equals(record.getStoreSigned()))
            .count();
    }

    private String resolveRoleText(String roleType) {
        if ("owner".equals(roleType)) {
            return "车主客户";
        }
        if ("salesman".equals(roleType)) {
            return "推广顾问";
        }
        if ("store".equals(roleType)) {
            return "门店伙伴";
        }
        if ("district_agent".equals(roleType)) {
            return "区代";
        }
        if ("city_agent".equals(roleType)) {
            return "市代";
        }
        if ("province_agent".equals(roleType)) {
            return "省代";
        }
        if ("admin".equals(roleType)) {
            return "总部";
        }
        return "普通用户";
    }

    private String resolveStepText(CarOrderCurrentStep currentStep) {
        return currentStep != null ? currentStep.getDesc() : "";
    }

    private String resolveManagerStatusText(String mgrStatus,
                                            int mgrOrderCount,
                                            int mgrTargetCount,
                                            int contractSigned) {
        if ("effective".equals(mgrStatus) || isPositive(contractSigned)) {
            return "已生效";
        }
        if ("approved".equals(mgrStatus) || mgrOrderCount >= mgrTargetCount) {
            return "已达标·可申请";
        }
        if ("applied".equals(mgrStatus)) {
            return "申请中";
        }
        return "未开始";
    }

    private String resolveManagerActionText(String mgrStatus, int mgrOrderCount, int mgrTargetCount) {
        if ("effective".equals(mgrStatus)) {
            return "查看";
        }
        if ("applied".equals(mgrStatus)) {
            return "处理中";
        }
        if (mgrOrderCount >= mgrTargetCount || "approved".equals(mgrStatus)) {
            return "去申请";
        }
        return "去达标";
    }

    private boolean isPositive(Integer value) {
        return value != null && value > 0;
    }

    private long valueOrDefault(Long value, long defaultValue) {
        return value != null ? value : defaultValue;
    }

    private String defaultString(String value) {
        return value != null ? value : "";
    }

    private int firstNonNull(Integer first, Integer second, int defaultValue) {
        if (first != null) {
            return first;
        }
        if (second != null) {
            return second;
        }
        return defaultValue;
    }

    private int firstNonNull(Integer first, int defaultValue) {
        return first != null ? first : defaultValue;
    }

    private String formatCurrency(long cents) {
        BigDecimal yuan = BigDecimal.valueOf(cents)
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
            .stripTrailingZeros();
        DecimalFormat format = new DecimalFormat("#,##0.##");
        return "¥" + format.format(yuan);
    }

    private static class VehicleContext {
        private final CarOrder order;
        private final CarOrderInfo orderInfo;
        private final CarVariant variant;
        private final CarModel model;

        private VehicleContext(CarOrder order, CarOrderInfo orderInfo, CarVariant variant, CarModel model) {
            this.order = order;
            this.orderInfo = orderInfo;
            this.variant = variant;
            this.model = model;
        }

        static VehicleContext of(CarOrder order, CarOrderInfo orderInfo, CarVariant variant, CarModel model) {
            return new VehicleContext(order, orderInfo, variant, model);
        }

        static VehicleContext empty() {
            return new VehicleContext(null, null, null, null);
        }

        boolean hasOrder() {
            return order != null;
        }

        CarOrder getOrder() {
            return order;
        }

        CarOrderInfo getOrderInfo() {
            return orderInfo;
        }

        CarVariant getVariant() {
            return variant;
        }

        CarModel getModel() {
            return model;
        }
    }
}
