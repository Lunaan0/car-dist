package com.ruoyi.server.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.CommissionBusinessRuleDTO;
import com.ruoyi.server.entity.dto.CommissionLevelRateDTO;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.vo.DeliveryOwnerPreviewVO;
import com.ruoyi.server.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.server.service.IDeliveryRuleConfigService;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
@RequiredArgsConstructor
public class DeliveryRuleConfigServiceImpl implements IDeliveryRuleConfigService {

    private static final String LEGACY_DELIVERY_INDEPENDENT_KEY = "dist.delivery.independent.enabled";
    private static final String LEGACY_EMPLOYEE_PRIORITY_KEY = "dist.delivery.employee.priority.enabled";

    private static final String DELIVERY_FEE_INDEPENDENT_KEY = "dist.delivery.service.fee.independent.enabled";
    private static final String STORE_INDEPENDENT_KEY = "dist.delivery.service.fee.store.enabled";
    private static final String STORE_EMPLOYEE_INDEPENDENT_KEY = "dist.delivery.service.fee.store.employee.enabled";
    private static final String SETTLEMENT_CYCLE_KEY = "dist.commission.settlement.cycle";
    private static final String WITHDRAW_THRESHOLD_KEY = "dist.commission.withdraw.threshold.cents";
    private static final String OWNER_REFERRAL_ENABLED_KEY = "dist.referral.owner.enabled";
    private static final String REFERRAL_ORDER_REWARD_KEY = "dist.referral.owner.order.reward.cents";
    private static final String REFERRAL_DELIVERY_REWARD_KEY = "dist.referral.owner.delivery.reward.cents";
    private static final String REFERRAL_STORE_REWARD_KEY = "dist.referral.owner.store.reward.cents";
    private static final String FREE_CAR_TARGET_KEY = "dist.referral.owner.free-car.target-count";
    private static final String FREE_CAR_PRICE_LIMIT_KEY = "dist.referral.owner.free-car.price-limit-cents";
    private static final String LOAN_SETTLEMENT_TARGET_KEY = "dist.referral.owner.v2.milestone-target";
    private static final String LOAN_SETTLEMENT_WINDOW_KEY = "dist.referral.owner.v2.window-months";
    private static final String LOAN_SETTLEMENT_PRICE_LIMIT_KEY = "dist.referral.owner.v2.car-price-limit-cents";
    private static final String MANAGER_REWARD_KEY = "dist.reward.manager.cents";
    private static final String DISTRIBUTOR_STORE_REWARD_KEY = "dist.reward.store.distributor.cents";
    private static final String STORE_STORE_REWARD_KEY = "dist.reward.store.store.cents";
    private static final String PROVINCE_NEW_STORE_REWARD_KEY = "dist.reward.province.new.store.cents";
    private static final String FIXED_NEW_CAR_ENABLED_KEY = "dist.commission.new_car.fixed.enabled";
    private static final String FIXED_NEW_CAR_ENABLED_FROM_KEY = "dist.commission.new_car.fixed.enabled.from";
    private static final String SALESMAN_DIRECT_REWARD_KEY = "dist.commission.new_car.salesman.direct.cents";
    private static final String STORE_DIRECT_REWARD_KEY = "dist.commission.new_car.store.direct.cents";
    private static final String STORE_ASSIST_REWARD_KEY = "dist.commission.new_car.store.assist.cents";
    private static final String PROVINCE_CAR_DIVIDEND_KEY = "dist.dividend.new_car.province.cents";
    private static final String CITY_CAR_DIVIDEND_KEY = "dist.dividend.new_car.city.cents";
    private static final String DISTRICT_CAR_DIVIDEND_KEY = "dist.dividend.new_car.district.cents";
    private static final String MANAGER_TARGET_ORDER_COUNT_KEY = "dist.manager.target.order.count";
    private static final String STORE_MILESTONE_ORDER_COUNT_KEY = "dist.reward.store.milestone.order.count";
    private static final String STORE_MILESTONE_REWARD_KEY = "dist.reward.store.milestone.cents";
    private static final String NEW_CAR_RULE_KEY = "dist.commission.business.new_car.rates";
    private static final String ACCESSORY_RULE_KEY = "dist.commission.business.accessory.rates";
    private static final String CHARGING_RULE_KEY = "dist.commission.business.charging.rates";
    private static final String AFTER_SALE_RULE_KEY = "dist.commission.business.after_sale.rates";
    private static final String INSURANCE_RULE_KEY = "dist.commission.business.insurance.rates";

    private static final String SETTLEMENT_CYCLE_MONTHLY = "monthly";
    private static final String SETTLEMENT_CYCLE_WEEKLY = "weekly";
    private static final String SETTLEMENT_CYCLE_DAILY = "daily";
    private static final String SETTLEMENT_CYCLE_MANUAL = "manual";
    private static final long DEFAULT_REFERRAL_ORDER_REWARD_CENTS = 200000L;
    private static final long DEFAULT_REFERRAL_DELIVERY_REWARD_CENTS = 300000L;
    private static final long DEFAULT_REFERRAL_STORE_REWARD_CENTS = 1000000L;
    private static final int DEFAULT_FREE_CAR_TARGET_COUNT = 10;
    private static final long DEFAULT_FREE_CAR_PRICE_LIMIT_CENTS = 20000000L;
    private static final long DEFAULT_MANAGER_REWARD_CENTS = 100000L;
    private static final long DEFAULT_DISTRIBUTOR_STORE_REWARD_CENTS = 1000000L;
    private static final long DEFAULT_STORE_STORE_REWARD_CENTS = 3000000L;
    private static final long DEFAULT_PROVINCE_NEW_STORE_REWARD_CENTS = 300000L;
    private static final long DEFAULT_SALESMAN_DIRECT_REWARD_CENTS = 500000L;
    private static final long DEFAULT_STORE_DIRECT_REWARD_CENTS = 500000L;
    private static final long DEFAULT_STORE_ASSIST_REWARD_CENTS = 100000L;
    private static final long DEFAULT_REGION_CAR_DIVIDEND_CENTS = 50000L;
    private static final int DEFAULT_MANAGER_TARGET_ORDER_COUNT = 3;
    private static final int DEFAULT_STORE_MILESTONE_ORDER_COUNT = 10;
    private static final long DEFAULT_STORE_MILESTONE_REWARD_CENTS = 11000000L;
    /**
     * 仅缓存旧版业务规则 JSON 推导出的生效时间，不缓存规则值本身。
     * 缓存键包含完整 JSON，因此后台修改规则后会使用新键重新推导，不会遮蔽 SysConfig 的 Redis 更新。
     */
    private final ConcurrentMap<String, LocalDateTime> legacyBusinessRuleEnabledFromCache = new ConcurrentHashMap<>();
    private static final Set<String> ALLOWED_SETTLEMENT_CYCLE = Set.of(
        SETTLEMENT_CYCLE_DAILY, SETTLEMENT_CYCLE_WEEKLY, SETTLEMENT_CYCLE_MONTHLY, SETTLEMENT_CYCLE_MANUAL
    );
    private static final List<String> BUSINESS_ORDER = List.of("new_car", "insurance", "accessory", "charging", "after_sale");
    private static final Map<String, String> BUSINESS_NAME_MAP = Map.of(
        "new_car", "车辆销售",
        "insurance", "保险",
        "accessory", "配件",
        "charging", "充电",
        "after_sale", "售后"
    );

    private final ISysConfigService sysConfigService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final ObjectMapper objectMapper;

    /**
     * 从系统参数表组装完整交付规则配置，兼容新旧配置键并补齐默认业务分佣规则。
     */
    @Override
    public DeliveryRuleConfigDTO getConfig() {
        DeliveryRuleConfigDTO config = defaultConfig();
        // 两个 legacy key 仍然可能被旧版本使用，因此读取时要作为新配置的兜底来源。
        config.setDeliveryFeeIndependentEnabled(getBooleanConfig(DELIVERY_FEE_INDEPENDENT_KEY,
            getBooleanConfig(LEGACY_DELIVERY_INDEPENDENT_KEY, false)));
        config.setStoreIndependentEnabled(getBooleanConfig(STORE_INDEPENDENT_KEY, false));
        config.setStoreEmployeeIndependentEnabled(getBooleanConfig(STORE_EMPLOYEE_INDEPENDENT_KEY,
            getBooleanConfig(LEGACY_EMPLOYEE_PRIORITY_KEY, false)));
        config.setSettlementCycle(getStringConfig(SETTLEMENT_CYCLE_KEY, SETTLEMENT_CYCLE_MONTHLY));
        config.setWithdrawThresholdCents(getLongConfig(WITHDRAW_THRESHOLD_KEY, 10000L));
        config.setOwnerReferralEnabled(getBooleanConfig(OWNER_REFERRAL_ENABLED_KEY, false));
        config.setReferralOrderRewardCents(getLongConfig(REFERRAL_ORDER_REWARD_KEY, DEFAULT_REFERRAL_ORDER_REWARD_CENTS));
        config.setReferralDeliveryRewardCents(getLongConfig(REFERRAL_DELIVERY_REWARD_KEY, DEFAULT_REFERRAL_DELIVERY_REWARD_CENTS));
        config.setReferralStoreRewardCents(getLongConfig(REFERRAL_STORE_REWARD_KEY, DEFAULT_REFERRAL_STORE_REWARD_CENTS));
        config.setFreeCarTargetCount(getIntegerConfig(FREE_CAR_TARGET_KEY, DEFAULT_FREE_CAR_TARGET_COUNT));
        config.setFreeCarPriceLimitCents(getLongConfig(FREE_CAR_PRICE_LIMIT_KEY, DEFAULT_FREE_CAR_PRICE_LIMIT_CENTS));
        config.setLoanSettlementTargetCount(getIntegerConfig(LOAN_SETTLEMENT_TARGET_KEY, 10));
        config.setLoanSettlementWindowMonths(getIntegerConfig(LOAN_SETTLEMENT_WINDOW_KEY, 36));
        config.setLoanSettlementCarPriceLimitCents(getLongConfig(LOAN_SETTLEMENT_PRICE_LIMIT_KEY, 20000000L));
        config.setManagerRewardCents(getLongConfig(MANAGER_REWARD_KEY, DEFAULT_MANAGER_REWARD_CENTS));
        config.setDistributorStoreRewardCents(getLongConfig(
            DISTRIBUTOR_STORE_REWARD_KEY, DEFAULT_DISTRIBUTOR_STORE_REWARD_CENTS));
        config.setStoreStoreRewardCents(getLongConfig(STORE_STORE_REWARD_KEY, DEFAULT_STORE_STORE_REWARD_CENTS));
        config.setProvinceNewStoreRewardCents(getLongConfig(
            PROVINCE_NEW_STORE_REWARD_KEY, DEFAULT_PROVINCE_NEW_STORE_REWARD_CENTS));
        config.setFixedNewCarCommissionEnabled(getBooleanConfig(FIXED_NEW_CAR_ENABLED_KEY, true));
        config.setFixedNewCarCommissionEnabledFrom(getDateTimeConfig(FIXED_NEW_CAR_ENABLED_FROM_KEY));
        config.setSalesmanDirectRewardCents(getLongConfig(SALESMAN_DIRECT_REWARD_KEY, DEFAULT_SALESMAN_DIRECT_REWARD_CENTS));
        config.setStoreDirectRewardCents(getLongConfig(STORE_DIRECT_REWARD_KEY, DEFAULT_STORE_DIRECT_REWARD_CENTS));
        config.setStoreAssistRewardCents(getLongConfig(STORE_ASSIST_REWARD_KEY, DEFAULT_STORE_ASSIST_REWARD_CENTS));
        config.setProvinceCarDividendCents(getLongConfig(PROVINCE_CAR_DIVIDEND_KEY, DEFAULT_REGION_CAR_DIVIDEND_CENTS));
        config.setCityCarDividendCents(getLongConfig(CITY_CAR_DIVIDEND_KEY, DEFAULT_REGION_CAR_DIVIDEND_CENTS));
        config.setDistrictCarDividendCents(getLongConfig(DISTRICT_CAR_DIVIDEND_KEY, DEFAULT_REGION_CAR_DIVIDEND_CENTS));
        config.setManagerTargetOrderCount(getIntegerConfig(MANAGER_TARGET_ORDER_COUNT_KEY, DEFAULT_MANAGER_TARGET_ORDER_COUNT));
        config.setStoreMilestoneOrderCount(getIntegerConfig(STORE_MILESTONE_ORDER_COUNT_KEY, DEFAULT_STORE_MILESTONE_ORDER_COUNT));
        config.setStoreMilestoneRewardCents(getLongConfig(STORE_MILESTONE_REWARD_KEY, DEFAULT_STORE_MILESTONE_REWARD_CENTS));
        config.setBusinessRules(loadBusinessRules());
        return config;
    }

    /**
     * 对外展示的奖励金额和后台表单金额保持解耦：开关关闭时，后台保存值只作为草稿保留，
     * App 首页、推广收益页以及其他前端读取奖励规则时统一返回既有默认金额。
     */
    @Override
    public OwnerReferralRewardRuleVO getEffectiveOwnerReferralRewardRule() {
        DeliveryRuleConfigDTO config = getConfig();
        boolean configApplied = Boolean.TRUE.equals(config.getOwnerReferralEnabled());
        long orderRewardCents = configApplied
            ? safeCents(config.getReferralOrderRewardCents(), DEFAULT_REFERRAL_ORDER_REWARD_CENTS)
            : DEFAULT_REFERRAL_ORDER_REWARD_CENTS;
        long deliveryRewardCents = configApplied
            ? safeCents(config.getReferralDeliveryRewardCents(), DEFAULT_REFERRAL_DELIVERY_REWARD_CENTS)
            : DEFAULT_REFERRAL_DELIVERY_REWARD_CENTS;
        long storeRewardCents = configApplied
            ? safeCents(config.getReferralStoreRewardCents(), DEFAULT_REFERRAL_STORE_REWARD_CENTS)
            : DEFAULT_REFERRAL_STORE_REWARD_CENTS;
        return OwnerReferralRewardRuleVO.builder()
            .ownerReferralEnabled(config.getOwnerReferralEnabled())
            .configApplied(configApplied)
            .referralOrderRewardCents(orderRewardCents)
            .referralDeliveryRewardCents(deliveryRewardCents)
            .referralSingleTotalRewardCents(orderRewardCents + deliveryRewardCents)
            .referralStoreRewardCents(storeRewardCents)
            .freeCarTargetCount(config.getFreeCarTargetCount())
            .freeCarPriceLimitCents(config.getFreeCarPriceLimitCents())
            .withdrawThresholdCents(config.getWithdrawThresholdCents())
            .build();
    }

    /**
     * 保存交付规则时把整份配置拆成多条系统参数，保证旧逻辑和新逻辑都能读到一致结果。
     */
    @Override
    public void saveConfig(DeliveryRuleConfigDTO dto) {
        validateConfig(dto);
        applyBusinessRuleEnabledFrom(dto.getBusinessRules(), loadBusinessRules(), LocalDateTime.now());
        upsertConfig(DELIVERY_FEE_INDEPENDENT_KEY, "车辆交付服务费独立结算总开关",
            String.valueOf(dto.getDeliveryFeeIndependentEnabled()),
            "控制车辆交付服务费是否启用独立结算逻辑");
        upsertConfig(STORE_INDEPENDENT_KEY, "门店交付服务费独立结算开关",
            String.valueOf(dto.getStoreIndependentEnabled()),
            "门店命中规则时，车辆交付服务费独立结算且不上抛分润");
        upsertConfig(STORE_EMPLOYEE_INDEPENDENT_KEY, "门店正式员工交付服务费独立结算开关",
            String.valueOf(dto.getStoreEmployeeIndependentEnabled()),
            "正式员工命中规则时，车辆交付服务费独立结算且不上抛分润");
        upsertConfig(SETTLEMENT_CYCLE_KEY, "全网分佣结算周期", dto.getSettlementCycle(),
            "统一配置车辆销售、配件、充电、售后分佣的结算周期");
        upsertConfig(WITHDRAW_THRESHOLD_KEY, "全网提现门槛(分)",
            String.valueOf(dto.getWithdrawThresholdCents()),
            "统一配置全网分佣提现门槛");
        upsertConfig(OWNER_REFERRAL_ENABLED_KEY, "车主转介绍奖励开关",
            String.valueOf(dto.getOwnerReferralEnabled()),
            "控制车主转介绍奖励规则是否生效");
        upsertConfig(REFERRAL_ORDER_REWARD_KEY, "车主转介绍下单奖励(分)",
            String.valueOf(dto.getReferralOrderRewardCents()),
            "车主转介绍客户完成下单后发放的奖励");
        upsertConfig(REFERRAL_DELIVERY_REWARD_KEY, "车主转介绍交付奖励(分)",
            String.valueOf(dto.getReferralDeliveryRewardCents()),
            "车主转介绍客户完成交付后发放的奖励");
        upsertConfig(REFERRAL_STORE_REWARD_KEY, "车主推荐门店奖励(分)",
            String.valueOf(dto.getReferralStoreRewardCents()),
            "车主成功推荐门店签约后发放的奖励");
        upsertConfig(FREE_CAR_TARGET_KEY, "免费车目标台数",
            String.valueOf(integerOrDefault(dto.getFreeCarTargetCount(), DEFAULT_FREE_CAR_TARGET_COUNT)),
            "按完成合同、尾款和交付的有效转介绍计数");
        upsertConfig(FREE_CAR_PRICE_LIMIT_KEY, "免费车补贴上限(分)",
            String.valueOf(valueOrDefault(dto.getFreeCarPriceLimitCents(), DEFAULT_FREE_CAR_PRICE_LIMIT_CENTS)),
            "超出补贴上限和车辆落地费用由用户承担");
        upsertConfig(LOAN_SETTLEMENT_TARGET_KEY, "贷款结清累计成交台数",
            String.valueOf(integerOrDefault(dto.getLoanSettlementTargetCount(), 10)),
            "贷款结清资格周期内完成合同、尾款和交付的有效推荐成交台数");
        upsertConfig(LOAN_SETTLEMENT_WINDOW_KEY, "贷款结清累计周期(月)",
            String.valueOf(integerOrDefault(dto.getLoanSettlementWindowMonths(), 36)),
            "从分销资格生效时间起计算的贷款结清资格周期");
        upsertConfig(LOAN_SETTLEMENT_PRICE_LIMIT_KEY, "贷款结清车型价格上限(分)",
            String.valueOf(valueOrDefault(dto.getLoanSettlementCarPriceLimitCents(), 20000000L)),
            "仅限制申请结清的本人贷款车辆裸车成交价");
        upsertConfig(MANAGER_REWARD_KEY, "营销主管管理奖(分)",
            String.valueOf(valueOrDefault(dto.getManagerRewardCents(), DEFAULT_MANAGER_REWARD_CENTS)),
            "下级推广订单完成后，首个有效同门店营销主管的管理奖");
        upsertConfig(DISTRIBUTOR_STORE_REWARD_KEY, "业务员推荐门店奖励(分)",
            String.valueOf(valueOrDefault(dto.getDistributorStoreRewardCents(), DEFAULT_DISTRIBUTOR_STORE_REWARD_CENTS)),
            "业务员推荐新门店并完成合作合同后的奖励");
        upsertConfig(STORE_STORE_REWARD_KEY, "门店推荐门店奖励(分)",
            String.valueOf(valueOrDefault(dto.getStoreStoreRewardCents(), DEFAULT_STORE_STORE_REWARD_CENTS)),
            "已生效门店推荐新门店并完成合作合同后的奖励");
        upsertConfig(PROVINCE_NEW_STORE_REWARD_KEY, "省级新增门店奖励(分)",
            String.valueOf(valueOrDefault(dto.getProvinceNewStoreRewardCents(), DEFAULT_PROVINCE_NEW_STORE_REWARD_CENTS)),
            "新门店合作合同生效后的省级新增门店奖励");
        boolean fixedEnabled = dto.getFixedNewCarCommissionEnabled() == null
            || Boolean.TRUE.equals(dto.getFixedNewCarCommissionEnabled());
        LocalDateTime storedEnabledFrom = getDateTimeConfig(FIXED_NEW_CAR_ENABLED_FROM_KEY);
        LocalDateTime enabledFrom = fixedEnabled
            ? (storedEnabledFrom == null ? LocalDateTime.now() : storedEnabledFrom) : null;
        upsertConfig(FIXED_NEW_CAR_ENABLED_KEY, "车辆销售固定金额分佣开关", String.valueOf(fixedEnabled),
            "开启后新车和二手车使用固定金额收益归属，以租代购沿用新车订单规则");
        upsertConfig(FIXED_NEW_CAR_ENABLED_FROM_KEY, "车辆销售固定金额分佣生效时间",
            enabledFrom == null ? "" : enabledFrom.toString(), "规则首次启用时间，历史订单不按新金额追溯重算");
        upsertConfig(SALESMAN_DIRECT_REWARD_KEY, "业务员直推车辆奖励(分)",
            String.valueOf(valueOrDefault(dto.getSalesmanDirectRewardCents(), DEFAULT_SALESMAN_DIRECT_REWARD_CENTS)), "业务员完成新车或二手车订单的默认收益");
        upsertConfig(STORE_DIRECT_REWARD_KEY, "门店自营车辆奖励(分)",
            String.valueOf(valueOrDefault(dto.getStoreDirectRewardCents(), DEFAULT_STORE_DIRECT_REWARD_CENTS)), "无业务员归属时门店获得的默认收益");
        upsertConfig(STORE_ASSIST_REWARD_KEY, "门店协作车辆奖励(分)",
            String.valueOf(valueOrDefault(dto.getStoreAssistRewardCents(), DEFAULT_STORE_ASSIST_REWARD_CENTS)), "业务员完成订单时门店获得的协作收益");
        upsertConfig(PROVINCE_CAR_DIVIDEND_KEY, "省代车辆销售月度分红(分)",
            String.valueOf(valueOrDefault(dto.getProvinceCarDividendCents(), DEFAULT_REGION_CAR_DIVIDEND_CENTS)), "省代订单级底表的默认月度分红金额");
        upsertConfig(CITY_CAR_DIVIDEND_KEY, "市代车辆销售月度分红(分)",
            String.valueOf(valueOrDefault(dto.getCityCarDividendCents(), DEFAULT_REGION_CAR_DIVIDEND_CENTS)), "市代订单级底表的默认月度分红金额");
        upsertConfig(DISTRICT_CAR_DIVIDEND_KEY, "区县代车辆销售月度分红(分)",
            String.valueOf(valueOrDefault(dto.getDistrictCarDividendCents(), DEFAULT_REGION_CAR_DIVIDEND_CENTS)), "区县代订单级底表的默认月度分红金额");
        upsertConfig(MANAGER_TARGET_ORDER_COUNT_KEY, "营销主管晋升订单数",
            String.valueOf(integerOrDefault(dto.getManagerTargetOrderCount(), DEFAULT_MANAGER_TARGET_ORDER_COUNT)), "达到目标后方可进入现有营销主管签约流程");
        upsertConfig(STORE_MILESTONE_ORDER_COUNT_KEY, "门店一次性奖励订单数",
            String.valueOf(integerOrDefault(dto.getStoreMilestoneOrderCount(), DEFAULT_STORE_MILESTONE_ORDER_COUNT)), "门店生命周期内首次达标的已付款已提车订单数");
        upsertConfig(STORE_MILESTONE_REWARD_KEY, "门店一次性里程碑奖励(分)",
            String.valueOf(valueOrDefault(dto.getStoreMilestoneRewardCents(), DEFAULT_STORE_MILESTONE_REWARD_CENTS)), "门店生命周期内只生成一次");
        upsertConfig(NEW_CAR_RULE_KEY, "车辆销售全网分佣比例",
            toJson(findBusinessRule(dto.getBusinessRules(), "new_car")),
            "新车、二手车和以租代购共用的车辆销售分佣比例");
        upsertConfig(ACCESSORY_RULE_KEY, "配件业务全网分佣比例",
            toJson(findBusinessRule(dto.getBusinessRules(), "accessory")),
            "配件业务六级分佣比例配置");
        upsertConfig(CHARGING_RULE_KEY, "充电业务全网分佣比例",
            toJson(findBusinessRule(dto.getBusinessRules(), "charging")),
            "充电业务六级分佣比例配置");
        upsertConfig(AFTER_SALE_RULE_KEY, "售后业务全网分佣比例",
            toJson(findBusinessRule(dto.getBusinessRules(), "after_sale")),
            "售后业务六级分佣比例配置");
        upsertConfig(INSURANCE_RULE_KEY, "保险业务全网分佣比例",
            toJson(findBusinessRule(dto.getBusinessRules(), "insurance")),
            "保险业务常规层级分佣比例配置");
        upsertConfig(LEGACY_DELIVERY_INDEPENDENT_KEY, "交付费独立结算开关",
            String.valueOf(dto.getDeliveryFeeIndependentEnabled()),
            "兼容旧版交付规则配置读取");
        upsertConfig(LEGACY_EMPLOYEE_PRIORITY_KEY, "正式员工优先承接开关",
            String.valueOf(dto.getStoreEmployeeIndependentEnabled()),
            "兼容旧版正式员工优先逻辑读取");
    }

    /**
     * 按当前交付规则推导交付服务费归属预览，用于后台解释“这笔钱最终归谁”。
     */
    @Override
    public DeliveryOwnerPreviewVO resolveDeliveryOwnerPreview(Long orderUserId, Long storeId) {
        DeliveryRuleConfigDTO config = getConfig();
        DistUser orderUser = orderUserId != null ? distUserService.getById(orderUserId) : null;
        DistStore store = storeId != null ? distStoreService.getById(storeId) : null;

        // 没开独立结算时直接走六级分佣链，不再继续判断门店或员工优先级。
        if (!Boolean.TRUE.equals(config.getDeliveryFeeIndependentEnabled())) {
            return buildPreview("chain", "六级分佣链",
                "当前未启用交付服务费独立结算，车辆交付服务费仍按六级组织链参与分润");
        }
        // 正式员工优先级最高，一旦命中就不再回退到门店或六级链路。
        if (Boolean.TRUE.equals(config.getStoreEmployeeIndependentEnabled())
            && orderUser != null
            && orderUser.getStoreId() != null
            && Boolean.TRUE.equals(orderUser.getIsStoreEmployee())) {
            return buildPreview("employee", resolveDistUserDisplayName(orderUser),
                "该成员已标记为门店正式员工，交付服务费按正式员工独立结算，不再被上级分润截留");
        }
        // 其次才是门店独立结算，仍未命中时才回到六级分佣链。
        if (Boolean.TRUE.equals(config.getStoreIndependentEnabled()) && store != null) {
            return buildPreview("store", store.getStoreName(),
                "当前按门店独立结算交付服务费，不再进入六级分佣链上抛分润");
        }
        return buildPreview("chain", "六级分佣链",
            "当前未命中门店/正式员工独立结算条件，车辆交付服务费仍按六级组织链参与分润");
    }

    /**
     * 整体校验配置结构，要求固定业务类型全集完整出现且每类分佣比例合法。
     */
    private void validateConfig(DeliveryRuleConfigDTO dto) {
        if (!ALLOWED_SETTLEMENT_CYCLE.contains(dto.getSettlementCycle())) {
            throw new ServiceException("结算周期仅支持 daily、weekly、monthly、manual");
        }
        if (dto.getBusinessRules() == null || dto.getBusinessRules().size() != BUSINESS_ORDER.size()) {
            throw new ServiceException("业务分佣规则必须完整覆盖车辆销售、保险、配件、充电、售后");
        }
        Map<String, CommissionBusinessRuleDTO> businessRuleMap = new LinkedHashMap<>();
        for (CommissionBusinessRuleDTO rule : dto.getBusinessRules()) {
            if (!BUSINESS_NAME_MAP.containsKey(rule.getBusinessType())) {
                throw new ServiceException("存在不支持的业务类型: " + rule.getBusinessType());
            }
            if (businessRuleMap.put(rule.getBusinessType(), rule) != null) {
                throw new ServiceException("业务分佣规则存在重复业务类型: " + rule.getBusinessType());
            }
            validateBusinessRate(rule);
        }
        for (String businessType : BUSINESS_ORDER) {
            if (!businessRuleMap.containsKey(businessType)) {
                throw new ServiceException("缺少业务分佣规则: " + BUSINESS_NAME_MAP.get(businessType));
            }
        }
    }

    /**
     * 单个业务类型的六级分佣总比例不能超过 100%。
     *
     * <p>总部比例和 distributorRate 均为兼容字段且不参与当前实际六级分佣。
     * 省/市/区/门店/业务员五级比例之和若超过 100%，平台将 payout 超过订单金额，
     * 造成直接资金损失，必须严格拦截。</p>
     */
    private void validateBusinessRate(CommissionBusinessRuleDTO rule) {
        CommissionLevelRateDTO rate = rule.getLevelRates();
        BigDecimal total = scaleRate(rate.getProvinceRate())
            .add(scaleRate(rate.getCityRate()))
            .add(scaleRate(rate.getDistrictRate()))
            .add(scaleRate(rate.getStoreRate()))
            .add(scaleRate(rate.getSalesmanRate()))
            ; // distributorRate 保留用于兼容旧配置 JSON，但不参与当前结算。
        if (total.compareTo(new BigDecimal("100.00")) > 0) {
            throw new ServiceException(rule.getBusinessName() + "业务分佣总比例不能超过100%，当前合计: " + total);
        }
    }

    private BigDecimal scaleRate(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 逐个业务类型读取系统参数，缺失或解析失败时回退到代码默认规则。
     */
    private List<CommissionBusinessRuleDTO> loadBusinessRules() {
        Map<String, CommissionBusinessRuleDTO> loaded = new LinkedHashMap<>();
        loaded.put("new_car", parseBusinessRuleConfig(NEW_CAR_RULE_KEY, defaultBusinessRule("new_car")));
        loaded.put("accessory", parseBusinessRuleConfig(ACCESSORY_RULE_KEY, defaultBusinessRule("accessory")));
        loaded.put("charging", parseBusinessRuleConfig(CHARGING_RULE_KEY, defaultBusinessRule("charging")));
        loaded.put("after_sale", parseBusinessRuleConfig(AFTER_SALE_RULE_KEY, defaultBusinessRule("after_sale")));
        loaded.put("insurance", parseBusinessRuleConfig(INSURANCE_RULE_KEY, defaultBusinessRule("insurance")));
        return new ArrayList<>(loaded.values());
    }

    /**
     * 单条业务规则需要做“尽量解析、缺字段兜底”的兼容处理，防止历史 JSON 结构不完整。
     */
    private CommissionBusinessRuleDTO parseBusinessRuleConfig(String configKey, CommissionBusinessRuleDTO defaultRule) {
        String configValue = sysConfigService.selectConfigByKey(configKey);
        if (StringUtils.isEmpty(configValue)) {
            return defaultRule;
        }
        try {
            CommissionBusinessRuleDTO parsed = objectMapper.readValue(
                configValue, CommissionBusinessRuleDTO.class);
            if (parsed.getLevelRates() == null) {
                parsed.setLevelRates(defaultLevelRates());
            }
            parsed.setBusinessType(defaultRule.getBusinessType());
            // 业务名称属于固定枚举展示文本，而非可配置的业务数据。历史系统参数可能已按错误字符集
            // 写入“??”等损坏值；始终按业务类型回填规范名称，既保证接口返回中文正确，也不会改变比例配置。
            parsed.setBusinessName(defaultRule.getBusinessName());
            if (parsed.getEnabled() == null) {
                parsed.setEnabled(defaultRule.getEnabled());
            }
            if (parsed.getEnabledFrom() == null) {
                // 仅旧版 JSON 缺少生效时间时回查元数据，当前格式的规则值始终直接从 Redis 读取。
                LocalDateTime enabledFrom = resolveLegacyBusinessRuleEnabledFrom(configKey, configValue);
                // 旧版规则 JSON 没有启用时间，只能以该配置最后一次落库时间作为最接近的生效边界。
                // 后续再次保存会把此值写入 JSON，比例调整时也不会反复重置在途订单的分佣资格。
                if (enabledFrom == null) {
                    return defaultRule;
                }
                parsed.setEnabledFrom(enabledFrom);
            }
            return parsed;
        } catch (JsonProcessingException ex) {
            return defaultRule;
        }
    }

    private LocalDateTime resolveLegacyBusinessRuleEnabledFrom(String configKey, String configValue) {
        String cacheKey = configKey + '\u0000' + configValue;
        LocalDateTime cachedEnabledFrom = legacyBusinessRuleEnabledFromCache.get(cacheKey);
        if (cachedEnabledFrom != null) {
            return cachedEnabledFrom;
        }
        Date configUpdateTime = sysConfigService.selectConfigUpdateTimeByKey(configKey);
        LocalDateTime enabledFrom = DateUtils.toLocalDateTime(configUpdateTime);
        if (enabledFrom == null) {
            return null;
        }
        LocalDateTime previousEnabledFrom = legacyBusinessRuleEnabledFromCache.putIfAbsent(cacheKey, enabledFrom);
        return previousEnabledFrom == null ? enabledFrom : previousEnabledFrom;
    }

    /**
     * 合并每类规则的启用时间，调用方传入的时间字段不能覆盖后台已经确认的业务边界。
     */
    void applyBusinessRuleEnabledFrom(List<CommissionBusinessRuleDTO> incomingRules,
                                      List<CommissionBusinessRuleDTO> storedRules,
                                      LocalDateTime now) {
        Map<String, CommissionBusinessRuleDTO> storedByType = storedRules.stream()
            .collect(java.util.stream.Collectors.toMap(CommissionBusinessRuleDTO::getBusinessType,
                item -> item, (left, right) -> left));
        for (CommissionBusinessRuleDTO incoming : incomingRules) {
            if (!Boolean.TRUE.equals(incoming.getEnabled())) {
                incoming.setEnabledFrom(null);
                continue;
            }
            CommissionBusinessRuleDTO stored = storedByType.get(incoming.getBusinessType());
            boolean remainsEnabled = stored != null && Boolean.TRUE.equals(stored.getEnabled())
                && stored.getEnabledFrom() != null;
            incoming.setEnabledFrom(remainsEnabled ? stored.getEnabledFrom() : now);
        }
    }

    private CommissionBusinessRuleDTO findBusinessRule(List<CommissionBusinessRuleDTO> rules, String businessType) {
        CommissionBusinessRuleDTO rule = rules.stream()
            .filter(item -> businessType.equals(item.getBusinessType()))
            .findFirst()
            .orElseThrow(() -> new ServiceException("缺少业务分佣规则: " + BUSINESS_NAME_MAP.get(businessType)));
        // 前端传入的名称只用于展示，不能覆盖服务端枚举。保存时同步修复既有错误字符集留下的名称。
        rule.setBusinessName(BUSINESS_NAME_MAP.get(businessType));
        return rule;
    }

    private DeliveryRuleConfigDTO defaultConfig() {
        DeliveryRuleConfigDTO dto = new DeliveryRuleConfigDTO();
        dto.setDeliveryFeeIndependentEnabled(false);
        dto.setStoreIndependentEnabled(false);
        dto.setStoreEmployeeIndependentEnabled(false);
        dto.setSettlementCycle(SETTLEMENT_CYCLE_MONTHLY);
        dto.setWithdrawThresholdCents(10000L);
        dto.setOwnerReferralEnabled(false);
        dto.setReferralOrderRewardCents(DEFAULT_REFERRAL_ORDER_REWARD_CENTS);
        dto.setReferralDeliveryRewardCents(DEFAULT_REFERRAL_DELIVERY_REWARD_CENTS);
        dto.setReferralStoreRewardCents(DEFAULT_REFERRAL_STORE_REWARD_CENTS);
        dto.setFreeCarTargetCount(DEFAULT_FREE_CAR_TARGET_COUNT);
        dto.setFreeCarPriceLimitCents(DEFAULT_FREE_CAR_PRICE_LIMIT_CENTS);
        dto.setLoanSettlementTargetCount(10);
        dto.setLoanSettlementWindowMonths(36);
        dto.setLoanSettlementCarPriceLimitCents(20000000L);
        dto.setManagerRewardCents(DEFAULT_MANAGER_REWARD_CENTS);
        dto.setDistributorStoreRewardCents(DEFAULT_DISTRIBUTOR_STORE_REWARD_CENTS);
        dto.setStoreStoreRewardCents(DEFAULT_STORE_STORE_REWARD_CENTS);
        dto.setProvinceNewStoreRewardCents(DEFAULT_PROVINCE_NEW_STORE_REWARD_CENTS);
        dto.setFixedNewCarCommissionEnabled(true);
        dto.setSalesmanDirectRewardCents(DEFAULT_SALESMAN_DIRECT_REWARD_CENTS);
        dto.setStoreDirectRewardCents(DEFAULT_STORE_DIRECT_REWARD_CENTS);
        dto.setStoreAssistRewardCents(DEFAULT_STORE_ASSIST_REWARD_CENTS);
        dto.setProvinceCarDividendCents(DEFAULT_REGION_CAR_DIVIDEND_CENTS);
        dto.setCityCarDividendCents(DEFAULT_REGION_CAR_DIVIDEND_CENTS);
        dto.setDistrictCarDividendCents(DEFAULT_REGION_CAR_DIVIDEND_CENTS);
        dto.setManagerTargetOrderCount(DEFAULT_MANAGER_TARGET_ORDER_COUNT);
        dto.setStoreMilestoneOrderCount(DEFAULT_STORE_MILESTONE_ORDER_COUNT);
        dto.setStoreMilestoneRewardCents(DEFAULT_STORE_MILESTONE_REWARD_CENTS);
        dto.setBusinessRules(loadDefaultBusinessRules());
        return dto;
    }

    private List<CommissionBusinessRuleDTO> loadDefaultBusinessRules() {
        List<CommissionBusinessRuleDTO> rules = new ArrayList<>();
        for (String businessType : BUSINESS_ORDER) {
            rules.add(defaultBusinessRule(businessType));
        }
        return rules;
    }

    private CommissionBusinessRuleDTO defaultBusinessRule(String businessType) {
        CommissionBusinessRuleDTO rule = new CommissionBusinessRuleDTO();
        rule.setBusinessType(businessType);
        rule.setBusinessName(BUSINESS_NAME_MAP.get(businessType));
        rule.setEnabled(true);
        // 仅新车支持下单阶段的业务员固定奖励；默认 0 表示不开启，不再隐含固定 2000 元。
        rule.setSalesmanOrderRewardCents(0L);
        rule.setLevelRates(defaultLevelRates());
        return rule;
    }

    private CommissionLevelRateDTO defaultLevelRates() {
        CommissionLevelRateDTO rate = new CommissionLevelRateDTO();
        rate.setHeadquartersRate(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        rate.setProvinceRate(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        rate.setCityRate(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        rate.setDistrictRate(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        rate.setStoreRate(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        rate.setSalesmanRate(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        return rate;
    }

    private DeliveryOwnerPreviewVO buildPreview(String ownerType, String ownerName, String ownerRemark) {
        DeliveryOwnerPreviewVO preview = new DeliveryOwnerPreviewVO();
        preview.setOwnerType(ownerType);
        preview.setOwnerName(ownerName);
        preview.setOwnerRemark(ownerRemark);
        return preview;
    }

    private String resolveDistUserDisplayName(DistUser distUser) {
        if (distUser == null) {
            return "-";
        }
        if (StringUtils.isNotEmpty(distUser.getRealName())) {
            return distUser.getRealName();
        }
        if (StringUtils.isNotEmpty(distUser.getUsername())) {
            return distUser.getUsername();
        }
        return "ID:" + distUser.getId();
    }

    private Boolean getBooleanConfig(String key, boolean defaultValue) {
        String value = sysConfigService.selectConfigByKey(key);
        if (StringUtils.isEmpty(value)) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value);
    }

    private Long getLongConfig(String key, long defaultValue) {
        String value = sysConfigService.selectConfigByKey(key);
        if (StringUtils.isEmpty(value)) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    private long safeCents(Long value, long defaultValue) {
        return value != null && value >= 0 ? value : defaultValue;
    }

    private Integer getIntegerConfig(String key, int defaultValue) {
        Long value = getLongConfig(key, defaultValue);
        return value == null || value > Integer.MAX_VALUE ? defaultValue : value.intValue();
    }

    private LocalDateTime getDateTimeConfig(String key) {
        String value = sysConfigService.selectConfigByKey(key);
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private int integerOrDefault(Integer value, int defaultValue) {
        return value == null ? defaultValue : value;
    }

    private long valueOrDefault(Long value, long defaultValue) {
        return value == null ? defaultValue : value;
    }

    private String getStringConfig(String key, String defaultValue) {
        String value = sysConfigService.selectConfigByKey(key);
        return StringUtils.isEmpty(value) ? defaultValue : value.trim().toLowerCase();
    }

    private String toJson(CommissionBusinessRuleDTO rule) {
        try {
            return objectMapper.writeValueAsString(rule);
        } catch (JsonProcessingException ex) {
            throw new ServiceException("业务分佣规则序列化失败");
        }
    }

    /**
     * 系统参数采用“存在则更新，不存在则插入”的方式维护，避免后台要求先手工建 key。
     */
    private void upsertConfig(String configKey, String configName, String configValue, String remark) {
        SysConfig query = new SysConfig();
        query.setConfigKey(configKey);
        List<SysConfig> configs = sysConfigService.selectConfigList(query);
        SysConfig config = configs.isEmpty() ? new SysConfig() : configs.get(0);
        config.setConfigKey(configKey);
        config.setConfigName(configName);
        config.setConfigValue(configValue);
        config.setConfigType("Y");
        config.setRemark(remark);
        if (config.getConfigId() == null) {
            config.setCreateBy(SecurityUtils.getUsername());
            sysConfigService.insertConfig(config);
        } else {
            config.setUpdateBy(SecurityUtils.getUsername());
            sysConfigService.updateConfig(config);
        }
    }
}
