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
import com.ruoyi.backend.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.service.AppMineService;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.CarOrderInfoService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.service.DistUserRoleService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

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
    private static final String REFERRAL_STATUS_CANCELLED = "cancelled";

    private final IDistUserService distUserService;
    private final ICarOrderService carOrderService;
    private final CarOrderInfoService carOrderInfoService;
    private final ICarVariantService carVariantService;
    private final ICarModelService carModelService;
    private final IDistReferralRewardService distReferralRewardService;
    private final DistReferralRecordService distReferralRecordService;
    private final DistUserRoleService distUserRoleService;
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

        // 一次查询齐页面需要的事实数据，再统一组装稳定的展示模型，避免前端重复实现业务口径。
        DistUserRole userRole = distUserRoleService.getById(distUserId);
        DistReferralReward referralReward = distReferralRewardService.getById(distUserId);
        List<DistReferralRecord> referralRecords = listReferralRecords(distUserId);
        VehicleContext vehicleContext = buildVehicleContext(distUserId);
        OwnerReferralRewardRuleVO ownerReferralRewardRule = deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule();

        return AppMineVO.builder()
            .userCard(buildUserCard(user))
            .orderTracking(buildOrderTracking(vehicleContext))
            .alerts(buildAlerts(vehicleContext))
            .referralProgress(buildReferralProgress(referralReward, referralRecords, ownerReferralRewardRule))
            .marketingManagerCard(buildMarketingManagerCard(userRole, referralReward))
            .storeContractCard(buildStoreContractCard(userRole))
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
            .promotionCode(user.getPromotionCode())
            .build();
    }

    /**
     * 当前车辆上下文只关注最近一笔未取消的新车订单，并补齐车型、配置和订单详情。
     * 订单可能由车主本人下单，也可能由业务员代客户下单，因此归属条件必须同时覆盖下单人与购车客户。
     */
    private VehicleContext buildVehicleContext(Long distUserId) {
        LambdaQueryWrapper<CarOrder> orderQuery = new LambdaQueryWrapper<CarOrder>()
            .and(wrapper -> wrapper.eq(CarOrder::getUserId, distUserId)
                .or()
                .eq(CarOrder::getCustomerUserId, distUserId))
            .eq(CarOrder::getOrderType, "new_car")
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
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
            .currentStep(orderInfo != null && orderInfo.getCurrentStep() != null
                ? orderInfo.getCurrentStep().getCode() : null)
            .estimatedFinishDays(orderInfo != null ? orderInfo.getEstimatedFinishDays() : null)
            .followerName(orderInfo != null ? orderInfo.getFollowerName() : "")
            // 返回枚举原始值供前端计算进度；历史订单字段为空时不能让整个 Mine 聚合失败。
            .paymentType(order.getPaymentType() != null ? order.getPaymentType().getValue() : "")
            .orderStatus(order.getOrderStatus() != null ? order.getOrderStatus().getCode() : "")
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
        long totalIncomeCents = valueOrDefault(reward != null ? reward.getTotalIncomeCents() : null, 0L);
        long availableIncomeCents = valueOrDefault(reward != null ? reward.getAvailableIncomeCents() : null, 0L);

        return AppMineVO.ReferralProgressVO.builder()
            .carReferralCnt(carReferralCnt)
            .carDeliveredCnt(carDeliveredCnt)
            .storeReferredCnt(storeReferredCnt)
            .milestoneTarget(milestoneTarget)
            .totalIncomeCents(totalIncomeCents)
            .availableIncomeCents(availableIncomeCents)
            .singleTotalCents(singleTotalCents)
            .orderPayCents(orderPayCents)
            .deliverySupplement(deliverySupplement)
            .storeReferralBonus(storeReferralBonus)
            .managerBonusCents(managerBonusCents)
            .build();
    }

    /**
     * 经理卡片只返回资格、进度、合同和奖励事实，展示文案由 App 统一生成。
     */
    private AppMineVO.MarketingManagerCardVO buildMarketingManagerCard(DistUserRole userRole,
                                                                       DistReferralReward reward) {
        boolean isMarketingMgr = userRole != null && Boolean.TRUE.equals(userRole.getIsMarketingMgr());
        String mgrStatus = userRole != null ? defaultString(userRole.getMgrStatus()) : "not_started";
        int mgrOrderCount = userRole != null && userRole.getMgrOrderCount() != null ? userRole.getMgrOrderCount() : 0;
        int mgrTargetCount = userRole != null && userRole.getMgrTargetCount() != null ? userRole.getMgrTargetCount() : 3;
        boolean contractSigned = userRole != null && Boolean.TRUE.equals(userRole.getContractSigned());
        long managerBonusCents = valueOrDefault(reward != null ? reward.getManagerBonusCents() : null, DEFAULT_MANAGER_BONUS_CENTS);

        return AppMineVO.MarketingManagerCardVO.builder()
            .isMarketingMgr(isMarketingMgr)
            .mgrStatus(mgrStatus)
            .mgrOrderCount(mgrOrderCount)
            .mgrTargetCount(mgrTargetCount)
            .contractSigned(contractSigned)
            .managerBonusCents(managerBonusCents)
            .build();
    }

    /**
     * 门店合同卡片直接反映当前签约状态以及合同编号、链接等摘要信息。
     */
    private AppMineVO.StoreContractCardVO buildStoreContractCard(DistUserRole userRole) {
        String ownerType = userRole != null && userRole.getOwnerType() != null
            ? userRole.getOwnerType().getCode() : "";
        boolean contractSigned = userRole != null && Boolean.TRUE.equals(userRole.getContractSigned());
        String mgrContractNo = userRole != null ? userRole.getMgrContractNo() : "";
        String mgrContractUrl = userRole != null ? userRole.getMgrContractUrl() : "";

        return AppMineVO.StoreContractCardVO.builder()
            .ownerType(ownerType)
            .contractSigned(contractSigned)
            .mgrContractNo(mgrContractNo)
            .mgrContractUrl(mgrContractUrl)
            .build();
    }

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
            .filter(record -> !REFERRAL_STATUS_CANCELLED.equals(record.getStatus()))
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
