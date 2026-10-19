package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistReferralReward;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.vo.AppMineVO;
import com.ruoyi.server.entity.vo.AppVehicleReminderVO;
import com.ruoyi.server.entity.vo.AppVehicleMaintenancePlanVO;
import com.ruoyi.server.entity.vo.AppRepaymentOverviewVO;
import com.ruoyi.server.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.mapper.CarFinanceCaseMapper;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarMaintenancePlanMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.apache.commons.lang3.StringUtils.defaultString;

/**
 * "我的"页面聚合服务
 */
@Service
@RequiredArgsConstructor
public class AppMineService {

    private static final long DEFAULT_SINGLE_TOTAL_CENTS = 500_000L;
    private static final long DEFAULT_ORDER_PAY_CENTS = 200_000L;
    private static final long DEFAULT_DELIVERY_SUPPLEMENT_CENTS = 300_000L;
    private static final long DEFAULT_STORE_REFERRAL_BONUS_CENTS = 1_000_000L;
    private static final long DEFAULT_MANAGER_BONUS_CENTS = 100_000L;
    private static final int DEFAULT_MILESTONE_TARGET = 10;
    private static final String REFERRAL_TYPE_CAR = "car";
    private static final String REFERRAL_TYPE_STORE = "store";
    private static final String REFERRAL_STATUS_CANCELLED = "cancelled";
    private static final String INSURANCE_POLICY_STATUS_EFFECTIVE = "effective";

    private final IDistUserService distUserService;
    private final ICarOrderService carOrderService;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final ICarVariantService carVariantService;
    private final ICarModelService carModelService;
    private final IDistReferralRewardService distReferralRewardService;
    private final IDistReferralRecordService distReferralRecordService;
    private final IDistUserRoleService distUserRoleService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final AppAvatarService appAvatarService;
    private final CarOrderRepaymentRecordMapper repaymentRecordMapper;
    private final CarFinanceCaseMapper financeCaseMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final CarMaintenancePlanMapper maintenancePlanMapper;
    private final DistributorEligibilityService distributorEligibilityService;
    private final PromotionCodeService promotionCodeService;
    private final ReferralIncomeProjectionService referralIncomeProjectionService;
    private final MarketingManagerTeamRuleService marketingManagerTeamRuleService;

    /**
     * “我的”页面聚合入口：把用户信息、车辆跟踪、提醒、推荐进度和经理/合同卡片一次性组装给前端。
     */
    public AppMineVO getMineInfo(Long distUserId) {
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return null;
        }
        appAvatarService.normalizeStoredAvatarObjectKey(user);

        // 按订单追踪与车辆提醒各自的业务口径查询事实数据，再统一组装稳定的展示模型。
        DistUserRole userRole = distUserRoleService.getById(distUserId);
        DistReferralReward referralReward = distReferralRewardService.getById(distUserId);
        List<DistReferralRecord> referralRecords = listReferralRecords(distUserId);
        // 订单追踪保留进行中订单；车辆提醒只使用已完成交车订单，两个业务口径不能混用。
        VehicleContext trackingContext = buildVehicleContext(distUserId, false);
        VehicleContext reminderContext = buildReminderVehicleContext(distUserId);
        DeliveryRuleConfigDTO deliveryRuleConfig = deliveryRuleConfigService.getConfig();
        OwnerReferralRewardRuleVO ownerReferralRewardRule = deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule();
        long managerRewardCents = effectiveCents(
            deliveryRuleConfig != null ? deliveryRuleConfig.getManagerRewardCents() : null,
            DEFAULT_MANAGER_BONUS_CENTS
        );
        ReferralIncomeProjectionService.Projection incomeProjection =
            referralIncomeProjectionService.calculate(distUserId);
        IDistReferralRewardService.LoanSettlementMilestoneProgress loanSettlementMilestoneProgress =
            distReferralRewardService.getLoanSettlementMilestoneProgress(distUserId);

        return AppMineVO.builder()
            .userCard(buildUserCard(user))
            .orderTracking(buildOrderTracking(trackingContext))
            .alerts(buildAlerts(reminderContext))
            .referralProgress(buildReferralProgress(referralReward, referralRecords,
                ownerReferralRewardRule, incomeProjection, managerRewardCents, userRole,
                loanSettlementMilestoneProgress))
            .marketingManagerCard(buildMarketingManagerCard(user, userRole, managerRewardCents))
            .storeContractCard(buildStoreContractCard(userRole))
            .build();
    }

    /**
     * 查询旧版单车辆提醒原始数据。多车辆场景以剩余保养里程最小的有效计划为准，
     * 金融、保险和保养字段均取自同一订单，避免返回一个由多台车辆拼接而成的提醒对象。
     */
    public AppVehicleReminderVO getVehicleReminder(Long distUserId) {
        AppVehicleMaintenancePlanVO maintenancePlan = findClosestMaintenancePlan(distUserId);
        VehicleContext context = maintenancePlan == null
            ? buildReminderVehicleContext(distUserId)
            : buildVehicleContextByOrderId(maintenancePlan.getOrderId(), distUserId);
        return buildVehicleReminder(context, maintenancePlan);
    }

    /**
     * 用户卡片只保留头像、角色和推广码等首页最关心的信息。
     */
    private AppMineVO.UserCardVO buildUserCard(DistUser user) {
        DistributorEligibilityService.PromotionEligibility eligibility =
            distributorEligibilityService.getPromotionEligibility(user);
        boolean canPromote = eligibility.canPromote();
        String promotionCode = canPromote
            ? promotionCodeService.assignOwnerCodeIfMissing(user.getId()) : null;
        return AppMineVO.UserCardVO.builder()
            .id(user.getId())
            .username(user.getUsername())
            .avatar(user.getAvatar())
            .phone(StringUtils.hide(user.getPhone(), 3, 7))
            // 晋升后的同一数据库账号仍以微信进入车主端，首页不能把底层 salesman 角色展示给车主。
            .roleType(com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(user)
                ? DistUserRoleType.OWNER.getCode()
                : (user.getRoleType() != null ? user.getRoleType().getCode() : ""))
            .promotionCode(promotionCode)
            .canPromote(canPromote)
            .promotionActivationState(eligibility.activationState())
            .qualificationOrderId(eligibility.qualificationOrderId())
            .build();
    }

    /**
     * 当前车辆上下文关注最近一笔已完成的新车或二手车订单，并补齐车型、配置和订单详情。
     * 订单可能由车主本人下单，也可能由业务员代客户下单，因此归属条件必须同时覆盖下单人与购车客户。
     */
    private VehicleContext buildVehicleContext(Long distUserId, boolean completedOnly) {
        LambdaQueryWrapper<CarOrder> orderQuery = new LambdaQueryWrapper<CarOrder>()
            .and(wrapper -> wrapper.eq(CarOrder::getUserId, distUserId)
                .or()
                .eq(CarOrder::getCustomerUserId, distUserId))
            .in(CarOrder::getOrderType, "new_car", "used_car")
            .eq(completedOnly, CarOrder::getOrderStatus, CarOrderStatus.COMPLETED)
            .ne(!completedOnly, CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .orderByDesc(CarOrder::getId)
            .last("limit 1");
        CarOrder order = carOrderService.getOne(orderQuery, false);
        if (order == null) {
            return VehicleContext.empty();
        }

        CarOrderInfo orderInfo = carOrderInfoMapper.selectById(order.getId());
        if (orderInfo == null) {
            return VehicleContext.of(order, null, null, null);
        }

        // 订单详情只存 variantId，因此车型信息要顺着 variant 再补一层 model。
        CarVariant variant = orderInfo.getVariantId() != null ? carVariantService.getById(orderInfo.getVariantId()) : null;
        CarModel model = variant != null && variant.getModelId() != null ? carModelService.getById(variant.getModelId()) : null;
        return VehicleContext.of(order, orderInfo, variant, model);
    }

    private VehicleContext buildReminderVehicleContext(Long distUserId) {
        AppRepaymentOverviewVO repaymentOverview = carOrderService.getRepaymentOverview(distUserId);
        if (repaymentOverview.getNearestDueLoan() == null) {
            return buildVehicleContext(distUserId, true);
        }
        Long orderId = repaymentOverview.getNearestDueLoan().getOrderId();
        CarOrder order = carOrderService.getById(orderId);
        if (order == null) return buildVehicleContext(distUserId, true);
        CarOrderInfo orderInfo = carOrderInfoMapper.selectById(orderId);
        CarVariant variant = orderInfo != null && orderInfo.getVariantId() != null
            ? carVariantService.getById(orderInfo.getVariantId()) : null;
        CarModel model = variant != null && variant.getModelId() != null
            ? carModelService.getById(variant.getModelId()) : null;
        return VehicleContext.of(order, orderInfo, variant, model);
    }

    private AppVehicleMaintenancePlanVO findClosestMaintenancePlan(Long distUserId) {
        List<AppVehicleMaintenancePlanVO> plans = maintenancePlanMapper.selectOwnerPlans(distUserId);
        return plans.isEmpty() ? null : plans.get(0);
    }

    /** 通过计划关联订单构建上下文时再次校验车主归属，防止脏关联把其他客户订单带入旧接口。 */
    private VehicleContext buildVehicleContextByOrderId(Long orderId, Long distUserId) {
        if (orderId == null) {
            return VehicleContext.empty();
        }
        CarOrder order = carOrderService.getOne(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getId, orderId)
            .and(wrapper -> wrapper.eq(CarOrder::getUserId, distUserId)
                .or()
                .eq(CarOrder::getCustomerUserId, distUserId))
            .last("LIMIT 1"), false);
        if (order == null) {
            return VehicleContext.empty();
        }
        CarOrderInfo orderInfo = carOrderInfoMapper.selectById(orderId);
        CarVariant variant = orderInfo != null && orderInfo.getVariantId() != null
            ? carVariantService.getById(orderInfo.getVariantId()) : null;
        CarModel model = variant != null && variant.getModelId() != null
            ? carModelService.getById(variant.getModelId()) : null;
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
     * 提醒卡片按已完成订单聚合金融档案、还款台账和车辆生命周期数据。
     */
    private AppMineVO.AlertsVO buildAlerts(VehicleContext context) {
        AppVehicleReminderVO reminder = buildVehicleReminder(context);
        if (reminder.getOrderId() == null) {
            return AppMineVO.AlertsVO.builder().build();
        }
        return AppMineVO.AlertsVO.builder()
            .vehicleOrderId(reminder.getOrderId())
            .paymentType(reminder.getPaymentType())
            .nextPaymentDate(reminder.getNextRepaymentDate())
            .nextPaymentAmountCents(reminder.getNextRepaymentAmountCents())
            .repaymentRecipientType(reminder.getRepaymentRecipientType())
            .repaymentInstitutionName(reminder.getRepaymentInstitutionName())
            .repaymentTotalPeriods(reminder.getRepaymentTotalPeriods())
            .financeStatus(reminder.getFinanceStatus())
            .expectedFundingDate(reminder.getExpectedFundingDate())
            .currentMileageKm(reminder.getCurrentMileageKm())
            .maintenanceRemainingKm(reminder.getMaintenanceRemainingKm())
            .nextMaintenanceMileageKm(reminder.getNextMaintenanceMileageKm())
            .insuranceExpireDate(reminder.getInsuranceExpireDate())
            // 兼容仍读取剩余天数的旧客户端；新页面使用到期日自行生成展示文案。
            .insuranceExpireDays(resolveInsuranceExpireDays(reminder.getInsuranceExpireDate()))
            .build();
    }

    private AppVehicleReminderVO buildVehicleReminder(VehicleContext context) {
        return buildVehicleReminder(context, null);
    }

    private AppVehicleReminderVO buildVehicleReminder(VehicleContext context,
                                                       AppVehicleMaintenancePlanVO maintenancePlan) {
        CarOrder order = context.getOrder();
        CarOrderInfo orderInfo = context.getOrderInfo();
        if (order == null) {
            return AppVehicleReminderVO.builder().build();
        }

        String paymentType = order.getPaymentType() != null ? order.getPaymentType().getValue() : null;
        boolean loanOrder = PaymentType.LOAN.equals(order.getPaymentType());
        CarOrderRepaymentRecord nextRepayment = loanOrder ? findNextRepayment(order.getId()) : null;
        CarFinanceCase financeCase = loanOrder ? findFinanceCase(order.getId()) : null;
        Integer currentMileageKm = maintenancePlan != null
            ? maintenancePlan.getCurrentMileageKm() : (orderInfo != null ? orderInfo.getMileageKm() : null);
        Integer maintenanceRemainingKm = maintenancePlan != null
            ? maintenancePlan.getRemainingMileageKm() : (orderInfo != null ? orderInfo.getMaintenanceRemainingKm() : null);
        LocalDate insuranceExpireDate = resolveInsuranceExpireDate(order.getId(), orderInfo);

        return AppVehicleReminderVO.builder()
            .orderId(order.getId())
            .paymentType(paymentType)
            .nextRepaymentPeriodNo(nextRepayment != null ? nextRepayment.getPeriodNo() : null)
            .nextRepaymentDate(resolveNextRepaymentDate(order, orderInfo, nextRepayment, financeCase))
            .nextRepaymentAmountCents(resolveNextRepaymentAmount(order, orderInfo, nextRepayment, financeCase))
            .nextRepaymentStatus(nextRepayment != null ? nextRepayment.getStatus() : null)
            .repaymentRecipientType(financeCase != null && StringUtils.isNotEmpty(financeCase.getRepaymentRecipientType())
                ? financeCase.getRepaymentRecipientType() : "bank")
            .repaymentInstitutionName(financeCase != null ? financeCase.getInstitutionName() : null)
            .repaymentTotalPeriods(financeCase != null ? financeCase.getTotalPeriods() : null)
            .financeStatus(financeCase != null ? financeCase.getStatus() : null)
            .expectedFundingDate(financeCase != null ? financeCase.getExpectedFundingDate() : null)
            .currentMileageKm(currentMileageKm)
            .mileageUpdateTime(maintenancePlan != null
                ? maintenancePlan.getMileageUpdateTime() : (orderInfo != null ? orderInfo.getMileageUpdateTime() : null))
            .mileageSource(maintenancePlan != null
                ? maintenancePlan.getMileageSource() : (orderInfo != null ? orderInfo.getMileageSource() : null))
            .maintenanceRemainingKm(maintenanceRemainingKm)
            .nextMaintenanceMileageKm(maintenancePlan != null
                ? maintenancePlan.getTargetMileageKm()
                : resolveNextMaintenanceMileage(currentMileageKm, maintenanceRemainingKm))
            .insuranceExpireDate(insuranceExpireDate)
            .insuranceExpireDays(resolveInsuranceExpireDays(insuranceExpireDate))
            .build();
    }

    /**
     * 同一订单可能分别签发交强险和商业险，提醒应采用有效保单中最早的到期日，避免遗漏任一险种。
     * 历史订单可能只有订单详情快照而没有保单台账，此时才回退快照以保持旧数据可用。
     */
    private LocalDate resolveInsuranceExpireDate(Long orderId, CarOrderInfo orderInfo) {
        CarInsurancePolicy policy = insurancePolicyMapper.selectOne(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getOrderId, orderId)
            .eq(CarInsurancePolicy::getStatus, INSURANCE_POLICY_STATUS_EFFECTIVE)
            .isNotNull(CarInsurancePolicy::getExpiryDate)
            .orderByAsc(CarInsurancePolicy::getExpiryDate)
            .orderByDesc(CarInsurancePolicy::getId)
            .last("limit 1"));
        if (policy != null && policy.getExpiryDate() != null) {
            return policy.getExpiryDate();
        }
        return orderInfo != null ? orderInfo.getInsuranceExpireDate() : null;
    }

    private CarOrderRepaymentRecord findNextRepayment(Long orderId) {
        return repaymentRecordMapper.selectOne(new LambdaQueryWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getOrderId, orderId)
            .isNotNull(CarOrderRepaymentRecord::getDueDate)
            .and(wrapper -> wrapper.notIn(CarOrderRepaymentRecord::getStatus, "paid", "closed")
                .or().isNull(CarOrderRepaymentRecord::getStatus))
            .orderByAsc(CarOrderRepaymentRecord::getDueDate)
            .orderByAsc(CarOrderRepaymentRecord::getPeriodNo)
            .orderByAsc(CarOrderRepaymentRecord::getId)
            .last("limit 1"));
    }

    private CarFinanceCase findFinanceCase(Long orderId) {
        return financeCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, orderId)
            .orderByDesc(CarFinanceCase::getId)
            .last("limit 1"));
    }

    private LocalDate resolveNextRepaymentDate(CarOrder order, CarOrderInfo orderInfo,
                                               CarOrderRepaymentRecord nextRepayment,
                                               CarFinanceCase financeCase) {
        if (!PaymentType.LOAN.equals(order.getPaymentType())) {
            return null;
        }
        if (isRepaymentSettled(orderInfo, financeCase)) {
            return null;
        }
        if (nextRepayment != null && nextRepayment.getDueDate() != null) {
            return nextRepayment.getDueDate();
        }
        if (orderInfo != null && orderInfo.getNextPaymentDate() != null) {
            return orderInfo.getNextPaymentDate();
        }
        if (financeCase != null && financeCase.getFirstRepaymentDate() != null) {
            return financeCase.getFirstRepaymentDate();
        }
        if (financeCase != null && financeCase.getFundedTime() != null) {
            return financeCase.getFundedTime().toLocalDate().plusMonths(1);
        }
        if (financeCase != null && financeCase.getExpectedFundingDate() != null) {
            // 兼容仅录入放款日的历史金融档案：月供默认从放款日顺延一个月进入首期还款。
            return financeCase.getExpectedFundingDate().plusMonths(1);
        }
        return null;
    }

    private Long resolveNextRepaymentAmount(CarOrder order, CarOrderInfo orderInfo,
                                            CarOrderRepaymentRecord nextRepayment,
                                            CarFinanceCase financeCase) {
        if (!PaymentType.LOAN.equals(order.getPaymentType())) {
            return null;
        }
        if (isRepaymentSettled(orderInfo, financeCase)) {
            return null;
        }
        if (nextRepayment != null && nextRepayment.getDueAmountCents() != null) {
            return nextRepayment.getDueAmountCents();
        }
        if (financeCase != null && financeCase.getMonthlyPaymentCents() != null) {
            return financeCase.getMonthlyPaymentCents();
        }
        return orderInfo != null ? orderInfo.getMonthlyPaymentCents() : null;
    }

    private boolean isRepaymentSettled(CarOrderInfo orderInfo, CarFinanceCase financeCase) {
        return financeCase != null && "settled".equals(financeCase.getStatus())
            || orderInfo != null && "settled".equals(orderInfo.getRepaymentStatus());
    }

    private Integer resolveNextMaintenanceMileage(Integer currentMileageKm, Integer maintenanceRemainingKm) {
        if (currentMileageKm == null || maintenanceRemainingKm == null) {
            return null;
        }
        // 剩余里程可以为负数，表示车辆已经超过建议保养里程；相加后仍可还原原始建议里程。
        return currentMileageKm + maintenanceRemainingKm;
    }

    /**
     * 推荐进度优先读取奖励表中的沉淀统计，缺值时再回退到实时推荐记录推导。
     */
    private Integer resolveInsuranceExpireDays(LocalDate expiryDate) {
        return expiryDate == null ? null : (int) java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), expiryDate);
    }

    private AppMineVO.ReferralProgressVO buildReferralProgress(DistReferralReward reward,
                                                               List<DistReferralRecord> referralRecords,
                                                               OwnerReferralRewardRuleVO ownerReferralRewardRule,
                                                               ReferralIncomeProjectionService.Projection incomeProjection,
                                                               long managerRewardCents,
                                                               DistUserRole userRole,
                                                               IDistReferralRewardService.LoanSettlementMilestoneProgress loanSettlementMilestoneProgress) {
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
        int milestoneTarget = loanSettlementMilestoneProgress != null
            && userRole != null && userRole.getReferralMilestoneTarget() != null
            ? userRole.getReferralMilestoneTarget()
            : firstNonNull(
            reward != null ? reward.getMilestoneTarget() : null,
            DEFAULT_MILESTONE_TARGET
        );
        int milestoneProgressCount = loanSettlementMilestoneProgress == null
            ? carReferralCnt : Math.max(0, loanSettlementMilestoneProgress.availableCount());
        long totalIncomeCents = incomeProjection.totalIncomeCents();
        long availableIncomeCents = incomeProjection.availableIncomeCents();

        return AppMineVO.ReferralProgressVO.builder()
            .carReferralCnt(carReferralCnt)
            .carDeliveredCnt(carDeliveredCnt)
            .storeReferredCnt(storeReferredCnt)
            .milestoneTarget(milestoneTarget)
            .milestoneProgressCount(milestoneProgressCount)
            .occupiedMonthlyOffsetCount(loanSettlementMilestoneProgress == null
                ? 0 : loanSettlementMilestoneProgress.occupiedMonthlyOffsetCount())
            .milestoneType(loanSettlementMilestoneProgress == null ? null : "clear_loan")
            .totalIncomeCents(totalIncomeCents)
            .availableIncomeCents(availableIncomeCents)
            .singleTotalCents(singleTotalCents)
            .orderPayCents(orderPayCents)
            .deliverySupplement(deliverySupplement)
            .storeReferralBonus(storeReferralBonus)
            .managerBonusCents(managerRewardCents)
            .build();
    }

    /**
     * 经理卡片只返回资格、进度、合同和奖励事实，展示文案由 App 统一生成。
     */
    private AppMineVO.MarketingManagerCardVO buildMarketingManagerCard(DistUser user,
                                                                       DistUserRole userRole,
                                                                       long managerRewardCents) {
        Long distUserId = user.getId();
        boolean isMarketingMgr = userRole != null && Boolean.TRUE.equals(userRole.getIsMarketingMgr());
        // 卡片展示实时资格数，不能因为角色缓存尚未被异步事件刷新而错误显示 0 单。
        int mgrOrderCount = distReferralRecordService.countMarketingManagerQualifiedOrders(distUserId);
        boolean contractSigned = userRole != null && Boolean.TRUE.equals(userRole.getContractSigned());
        boolean effective = marketingManagerTeamRuleService.isEffectiveManager(user, userRole);
        Integer configuredTarget = deliveryRuleConfigService.getConfig().getManagerTargetOrderCount();
        int mgrTargetCount = effective && userRole.getMgrTargetCount() != null
            ? userRole.getMgrTargetCount() : (configuredTarget == null || configuredTarget < 1 ? 3 : configuredTarget);
        String mgrStatus = effective ? "effective"
            : (userRole != null && StringUtils.isNotEmpty(userRole.getMgrStatus())
                ? userRole.getMgrStatus()
                : (mgrOrderCount >= mgrTargetCount ? "qualified" : "not_qualified"));
        return AppMineVO.MarketingManagerCardVO.builder()
            .isMarketingMgr(isMarketingMgr)
            .mgrStatus(mgrStatus)
            .mgrOrderCount(mgrOrderCount)
            .mgrTargetCount(mgrTargetCount)
            .contractSigned(contractSigned)
            // 卡片展示当前后台规则；历史已结算金额仍以奖励台账快照为准。
            .managerBonusCents(managerRewardCents)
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
