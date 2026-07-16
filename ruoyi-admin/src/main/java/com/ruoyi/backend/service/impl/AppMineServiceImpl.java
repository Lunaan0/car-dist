package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.vo.AppMineVO;
import com.ruoyi.backend.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.service.AppMineService;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.ICarOrderInfoService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistReferralRecordService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserRoleService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDate;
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
    private final IDistStoreService distStoreService;
    private final IDistUserRoleService distUserRoleService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;

    /**
     * “我的”页面聚合入口：把用户信息、车辆跟踪、提醒、推荐进度和经理/合同卡片一次性组装给前端。
     */
    @Override
    public AppMineVO getMineInfo(Long distUserId) {
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return null;
        }

        // 查询页面所需的原始记录；展示文案和计算字段由 App 负责。
        DistUserRole userRole = distUserRoleService.getById(distUserId);
        DistReferralReward referralReward = distReferralRewardService.getById(distUserId);
        VehicleContext vehicleContext = buildVehicleContext(distUserId);
        DistStore store = resolveStore(user, vehicleContext.getOrder());
        OwnerReferralRewardRuleVO ownerReferralRewardRule = deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule();

        return AppMineVO.builder()
            .user(toUserRaw(user))
            .order(toOrderRaw(vehicleContext.getOrder()))
            .orderInfo(toOrderInfoRaw(vehicleContext.getOrderInfo()))
            .model(toModelRaw(vehicleContext.getModel()))
            .variant(toVariantRaw(vehicleContext.getVariant()))
            .referralReward(toReferralRewardRaw(referralReward))
            .userRole(toUserRoleRaw(userRole))
            .store(toStoreRaw(store))
            .rewardRule(ownerReferralRewardRule)
            .build();
    }

    private AppMineVO.UserRawVO toUserRaw(DistUser user) {
        return user == null ? null : AppMineVO.UserRawVO.builder()
            .id(user.getId())
            .username(user.getUsername())
            .realName(user.getRealName())
            .avatar(user.getAvatar())
            .roleType(user.getRoleType() != null ? user.getRoleType().getCode() : null)
            .promotionCode(user.getPromotionCode())
            .level(user.getLevel() != null ? user.getLevel().getCode() : null)
            .storeId(user.getStoreId())
            .build();
    }

    private AppMineVO.OrderRawVO toOrderRaw(CarOrder order) {
        return order == null ? null : AppMineVO.OrderRawVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .storeId(order.getStoreId())
            .paymentType(order.getPaymentType() != null ? order.getPaymentType().getValue() : null)
            .orderStatus(order.getOrderStatus() != null ? order.getOrderStatus().getCode() : null)
            .orderPaidTime(order.getOrderPaidTime())
            .deliveredTime(order.getDeliveredTime())
            .build();
    }

    private AppMineVO.OrderInfoRawVO toOrderInfoRaw(CarOrderInfo orderInfo) {
        return orderInfo == null ? null : AppMineVO.OrderInfoRawVO.builder()
            .orderId(orderInfo.getOrderId())
            .variantId(orderInfo.getVariantId())
            .vehicleColor(orderInfo.getVehicleColor())
            .vin(orderInfo.getVin())
            .purchaseDate(orderInfo.getPurchaseDate())
            .mileageKm(orderInfo.getMileageKm())
            .insuranceExpireDate(orderInfo.getInsuranceExpireDate())
            .currentStep(orderInfo.getCurrentStep() != null ? orderInfo.getCurrentStep().getCode() : null)
            .estimatedFinishDays(orderInfo.getEstimatedFinishDays())
            .followerId(orderInfo.getFollowerId())
            .followerName(orderInfo.getFollowerName())
            .nextPaymentDate(orderInfo.getNextPaymentDate())
            .maintenanceRemainingKm(orderInfo.getMaintenanceRemainingKm())
            .insuranceExpireDays(resolveInsuranceExpireDays(orderInfo.getInsuranceExpireDate()))
            .monthlyPaymentCents(orderInfo.getMonthlyPaymentCents())
            .paidPeriods(orderInfo.getPaidPeriods())
            .remainingPrincipalCents(orderInfo.getRemainingPrincipalCents())
            .lastPaymentDate(orderInfo.getLastPaymentDate())
            .repaymentBank(orderInfo.getRepaymentBank())
            .repaymentStatus(orderInfo.getRepaymentStatus())
            .build();
    }

    private AppMineVO.ModelRawVO toModelRaw(CarModel model) {
        return model == null ? null : AppMineVO.ModelRawVO.builder()
            .id(model.getId())
            .name(model.getName())
            .imagePath(model.getImagePath())
            .build();
    }

    private AppMineVO.VariantRawVO toVariantRaw(CarVariant variant) {
        return variant == null ? null : AppMineVO.VariantRawVO.builder()
            .id(variant.getId())
            .modelId(variant.getModelId())
            .name(variant.getName())
            .build();
    }

    private AppMineVO.DistReferralRewardRawVO toReferralRewardRaw(DistReferralReward reward) {
        return reward == null ? null : AppMineVO.DistReferralRewardRawVO.builder()
            .userId(reward.getUserId())
            .totalReferred(reward.getTotalReferred())
            .carReferralCnt(reward.getCarReferralCnt())
            .carDeliveredCnt(reward.getCarDeliveredCnt())
            .milestoneTarget(reward.getMilestoneTarget())
            .milestoneClaimed(reward.getMilestoneClaimed())
            .singleTotalCents(reward.getSingleTotalCents())
            .orderPayCents(reward.getOrderPayCents())
            .deliverySupplement(reward.getDeliverySupplement())
            .storeReferralBonus(reward.getStoreReferralBonus())
            .storeReferredCnt(reward.getStoreReferredCnt())
            .totalIncomeCents(reward.getTotalIncomeCents())
            .pendingIncomeCents(reward.getPendingIncomeCents())
            .availableIncomeCents(reward.getAvailableIncomeCents())
            .settledIncomeCents(reward.getSettledIncomeCents())
            .reversedIncomeCents(reward.getReversedIncomeCents())
            .managerBonusCents(reward.getManagerBonusCents())
            .managerBonusTotalCents(reward.getManagerBonusTotalCents())
            .milestoneRewardTotalCents(reward.getMilestoneRewardTotalCents())
            .build();
    }

    private AppMineVO.UserRoleRawVO toUserRoleRaw(DistUserRole userRole) {
        return userRole == null ? null : AppMineVO.UserRoleRawVO.builder()
            .userId(userRole.getUserId())
            .ownerType(userRole.getOwnerType() != null ? userRole.getOwnerType().getCode() : null)
            .isDistributor(userRole.getIsDistributor())
            .distributorStatus(userRole.getDistributorStatus() != null ? userRole.getDistributorStatus().getCode() : null)
            .distributorEffectiveAt(userRole.getDistributorEffectiveAt())
            .isMarketingMgr(userRole.getIsMarketingMgr())
            .mgrStatus(userRole.getMgrStatus())
            .mgrOrderCount(userRole.getMgrOrderCount())
            .mgrTargetCount(userRole.getMgrTargetCount())
            .contractSigned(userRole.getContractSigned())
            .mgrContractNo(userRole.getMgrContractNo())
            .mgrContractUrl(userRole.getMgrContractUrl())
            .mgrEffectiveAt(userRole.getMgrEffectiveAt())
            .build();
    }

    /**
     * 个人档案中的归属门店优先使用用户当前组织归属；历史用户没有维护该字段时，
     * 再回退到最近购车订单的门店，避免为了档案页额外增加一次前端请求。
     */
    private DistStore resolveStore(DistUser user, CarOrder order) {
        Long storeId = user != null ? user.getStoreId() : null;
        if (storeId == null && order != null) {
            storeId = order.getStoreId();
        }
        return storeId != null ? distStoreService.getById(storeId) : null;
    }

    private AppMineVO.StoreRawVO toStoreRaw(DistStore store) {
        return store == null ? null : AppMineVO.StoreRawVO.builder()
            .id(store.getId())
            .storeName(store.getStoreName())
            .build();
    }

    /**
     * 用户卡片只保留头像、角色和推广码等首页最关心的信息。
     */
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

    /**
     * 当前车辆上下文只关注最近一笔未取消的新车订单，并补齐车型、配置和订单详情。
     */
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

        // 订单详情只存 variantId，因此车型信息要顺着 variant 再补一层 model。
        CarVariant variant = orderInfo.getVariantId() != null ? carVariantService.getById(orderInfo.getVariantId()) : null;
        CarModel model = variant != null && variant.getModelId() != null ? carModelService.getById(variant.getModelId()) : null;
        return VehicleContext.of(order, orderInfo, variant, model);
    }

    /**
     * 订单跟踪卡片依赖车辆上下文，有订单才展示跟踪信息，否则返回空卡片。
     */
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

    /**
     * 提醒卡片只从订单详情里提取月供、保养和保险三个与车生命周期相关的字段。
     */
    private AppMineVO.AlertsVO buildAlerts(VehicleContext context) {
        CarOrderInfo orderInfo = context.getOrderInfo();
        if (orderInfo == null) {
            return AppMineVO.AlertsVO.builder().build();
        }
        return AppMineVO.AlertsVO.builder()
            .nextPaymentDate(orderInfo.getNextPaymentDate())
            .maintenanceRemainingKm(orderInfo.getMaintenanceRemainingKm())
            .insuranceExpireDays(resolveInsuranceExpireDays(orderInfo.getInsuranceExpireDate()))
            .build();
    }

    /**
     * 推荐进度优先读取奖励表中的沉淀统计，缺值时再回退到实时推荐记录推导。
     */
    private Integer resolveInsuranceExpireDays(LocalDate expiryDate) {
        return expiryDate == null ? null : (int) java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), expiryDate);
    }

    private AppMineVO.ReferralProgressVO buildReferralProgress(DistReferralReward reward,
                                                               List<DistReferralRecord> referralRecords,
                                                               OwnerReferralRewardRuleVO ownerReferralRewardRule) {
        long orderPayCents = effectiveCents(
            ownerReferralRewardRule != null ? ownerReferralRewardRule.getReferralOrderRewardCents() : null,
            DEFAULT_ORDER_PAY_CENTS
        );
        long deliverySupplement = effectiveCents(
            ownerReferralRewardRule != null ? ownerReferralRewardRule.getReferralDeliveryRewardCents() : null,
            DEFAULT_DELIVERY_SUPPLEMENT_CENTS
        );
        long singleTotalCents = effectiveCents(
            ownerReferralRewardRule != null ? ownerReferralRewardRule.getReferralSingleTotalRewardCents() : null,
            orderPayCents + deliverySupplement
        );
        long storeReferralBonus = effectiveCents(
            ownerReferralRewardRule != null ? ownerReferralRewardRule.getReferralStoreRewardCents() : null,
            DEFAULT_STORE_REFERRAL_BONUS_CENTS
        );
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
        // 里程碑进度统一按“已交付车辆数 / 目标台数”来算，和收益中心口径保持一致。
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

    /**
     * 经理卡片负责把经理状态、达标单量和合同签署状态折算成面向前端的展示文案。
     */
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

    /**
     * 门店合同卡片直接反映当前签约状态以及合同编号、链接等摘要信息。
     */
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

    /**
     * 推荐进度相关统计统一基于当前用户作为 referrer 的推荐记录。
     */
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

    /**
     * 已交付车辆数沿用推荐奖励口径，只认 delivered/completed 两类状态。
     */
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

    /**
     * 经理展示状态同时看经理状态码、达标单量以及是否已签署合同。
     */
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

    /**
     * 卡片操作文案跟随经理状态变化：未达标、可申请、处理中、已生效分别对应不同动作。
     */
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

    private long effectiveCents(Long value, long defaultValue) {
        return value != null && value >= 0 ? value : defaultValue;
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

    /**
     * “我的”页面内部使用的车辆上下文快照，避免在多个卡片之间传递零散字段。
     */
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
