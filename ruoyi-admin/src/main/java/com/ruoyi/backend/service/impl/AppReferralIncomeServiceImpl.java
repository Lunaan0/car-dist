package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.service.AppReferralIncomeService;
import com.ruoyi.backend.service.IDistReferralRecordService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.service.IDistUserRoleService;
import com.ruoyi.backend.service.IDistUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * App 推广收益详情页聚合服务实现
 */
@Service
@RequiredArgsConstructor
public class AppReferralIncomeServiceImpl implements AppReferralIncomeService {

    private static final long DEFAULT_SINGLE_TOTAL_CENTS = 500_000L;
    private static final long DEFAULT_ORDER_PAY_CENTS = 200_000L;
    private static final long DEFAULT_DELIVERY_SUPPLEMENT_CENTS = 300_000L;
    private static final long DEFAULT_STORE_REFERRAL_BONUS_CENTS = 1_000_000L;
    private static final int DEFAULT_MILESTONE_TARGET = 10;
    private static final int DEFAULT_ORDER_PAY_DELAY_HRS = 24;
    private static final int DEFAULT_DELIVERY_DELAY_DAYS = 3;
    private static final String REFERRAL_TYPE_CAR = "car";
    private static final String REFERRAL_TYPE_STORE = "store";
    // Cancelled records are excluded from active referral progress.
    private static final String STATUS_CANCELLED = "cancelled";

    private final IDistUserService distUserService;
    private final IDistUserRoleService distUserRoleService;
    private final IDistReferralRewardService distReferralRewardService;
    private final IDistReferralRecordService distReferralRecordService;

    @Override
    public AppReferralIncomeVO getIncomeInfo(Long distUserId) {
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return null;
        }

        DistUserRole userRole = distUserRoleService.getById(distUserId);
        DistReferralReward reward = distReferralRewardService.getById(distUserId);
        List<DistReferralRecord> records = listReferralRecords(distUserId);

        RewardRule rule = RewardRule.from(reward);
        return AppReferralIncomeVO.builder()
            .profileCard(buildProfileCard(user, userRole))
            .ownerTypeTabs(buildOwnerTypeTabs(userRole))
            .milestoneProgress(buildMilestoneProgress(reward, records, rule))
            .carRewardRule(buildCarRewardRule(rule))
            .storeRewardRule(buildStoreRewardRule(reward, records, rule))
            .referralRecords(buildReferralRecords(records, rule))
            .shareAction(buildShareAction(user))
            .build();
    }

    private AppReferralIncomeVO.ProfileCardVO buildProfileCard(DistUser user, DistUserRole userRole) {
        String distributorStatus = userRole != null && userRole.getDistributorStatus() != null
            ? userRole.getDistributorStatus().getCode().toLowerCase()
            : "inactive";
        String promotionCode = hasText(user.getPromotionCode()) ? user.getPromotionCode() : "";
        return AppReferralIncomeVO.ProfileCardVO.builder()
            .userId(user.getId())
            .username(user.getUsername())
            .promotionCode(promotionCode)
            .distributorStatus(distributorStatus)
            .statusText(resolveDistributorStatusText(distributorStatus))
            .effectiveText("推广码 " + defaultString(promotionCode) + " · " + resolveDistributorEffectiveText(distributorStatus))
            .description("下单支付定金后系统自动授予，资格终身有效，与车款还清状态无关")
            .build();
    }

    private List<AppReferralIncomeVO.OwnerTypeTabVO> buildOwnerTypeTabs(DistUserRole userRole) {
        String ownerType = userRole != null && hasText(userRole.getOwnerType().getMessage())
            ? userRole.getOwnerType().getMessage()
            : "good_credit_delivered";
        return Arrays.asList(
            AppReferralIncomeVO.OwnerTypeTabVO.builder()
                .code("good_credit_delivered")
                .title("好征信·提车")
                .description("每推介1台成功交付，系统自动抵扣当月月供，贷款结清后可提现剩余奖励。")
                .selected("good_credit_delivered".equals(ownerType))
                .build(),
            AppReferralIncomeVO.OwnerTypeTabVO.builder()
                .code("bad_credit_pending")
                .title("差征信·未提")
                .description("订单仍在流程中，奖励按下单与提车节点分段发放。")
                .selected("bad_credit_pending".equals(ownerType))
                .build(),
            AppReferralIncomeVO.OwnerTypeTabVO.builder()
                .code("pure_promotion")
                .title("纯推广")
                .description("不参与购车月供抵扣，奖励按平台规则到账或结算。")
                .selected("pure_promotion".equals(ownerType))
                .build()
        );
    }

    private AppReferralIncomeVO.MilestoneProgressVO buildMilestoneProgress(DistReferralReward reward,
                                                                           List<DistReferralRecord> records,
                                                                           RewardRule rule) {
        int currentCount = firstNonNull(reward != null ? reward.getCarDeliveredCnt() : null, countDeliveredCars(records));
        int targetCount = rule.milestoneTarget;
        int progressPercent = targetCount <= 0 ? 0 : Math.min(100, currentCount * 100 / targetCount);
        boolean reached = currentCount >= targetCount;
        Integer milestoneClaimed = reward != null ? reward.getMilestoneClaimed() : null;
        String claimStatus = reached ? (Integer.valueOf(1).equals(milestoneClaimed) ? "claimed" : "claimable") : "pending";
        return AppReferralIncomeVO.MilestoneProgressVO.builder()
            .currentCount(currentCount)
            .targetCount(targetCount)
            .progressPercent(progressPercent)
            .progressText(currentCount + "/" + targetCount)
            .reached(reached)
            .claimStatus(claimStatus)
            .claimStatusText(resolveClaimStatusText(claimStatus))
            .tipText("满" + targetCount + "台推荐介绍一辆清全额贷款，此机会仅一次，达成后继续只可提现金奖励")
            .build();
    }

    private AppReferralIncomeVO.CarRewardRuleVO buildCarRewardRule(RewardRule rule) {
        return AppReferralIncomeVO.CarRewardRuleVO.builder()
            .singleTotalCents(rule.singleTotalCents)
            .singleTotalText(formatCurrency(rule.singleTotalCents))
            .orderPayCents(rule.orderPayCents)
            .orderPayText(formatCurrency(rule.orderPayCents))
            .deliverySupplement(rule.deliverySupplement)
            .deliverySupplementText(formatCurrency(rule.deliverySupplement))
            .orderPayDelayHrs(rule.orderPayDelayHrs)
            .deliveryDelayDays(rule.deliveryDelayDays)
            .orderPayDesc("订单确认后 " + rule.orderPayDelayHrs + " 小时内到账")
            .deliveryDesc("实际提车后 " + rule.deliveryDelayDays + " 个工作日补发")
            .totalText(formatCurrency(rule.singleTotalCents))
            .build();
    }

    private AppReferralIncomeVO.StoreRewardRuleVO buildStoreRewardRule(DistReferralReward reward,
                                                                       List<DistReferralRecord> records,
                                                                       RewardRule rule) {
        int storeReferredCnt = firstNonNull(reward != null ? reward.getStoreReferredCnt() : null, countSignedStores(records));
        return AppReferralIncomeVO.StoreRewardRuleVO.builder()
            .storeReferralBonus(rule.storeReferralBonus)
            .storeReferralBonusText(formatCurrency(rule.storeReferralBonus))
            .storeReferredCnt(storeReferredCnt)
            .description("推荐一家门店成功加盟即得 " + formatCurrency(rule.storeReferralBonus) + "，成功签约后一次性结算，不限数量。")
            .build();
    }

    private List<AppReferralIncomeVO.ReferralRecordVO> buildReferralRecords(List<DistReferralRecord> records,
                                                                            RewardRule rule) {
        return records.stream()
            .map(record -> buildReferralRecord(record, rule))
            .collect(Collectors.toList());
    }

    private AppReferralIncomeVO.ReferralRecordVO buildReferralRecord(DistReferralRecord record, RewardRule rule) {
        String status = resolveRecordStatus(record);
        boolean storeRecord = REFERRAL_TYPE_STORE.equals(record.getReferralType());
        long orderBonus = valueOrDefault(record.getOrderBonusCents(), rule.orderPayCents);
        long deliveryBonus = valueOrDefault(record.getDeliveryBonusCents(), rule.deliverySupplement);
        long storeBonus = valueOrDefault(record.getTotalBonusCents(), rule.storeReferralBonus);
        String targetName = storeRecord ? record.getStoreName() : record.getCarModelName();
        return AppReferralIncomeVO.ReferralRecordVO.builder()
            .id(record.getId())
            .referralType(record.getReferralType())
            .referralTypeText(storeRecord ? "推荐门店" : "推荐购车")
            .refereeName(defaultDisplay(record.getRefereeName()))
            .targetName(defaultDisplay(targetName))
            .orderId(record.getOrderId())
            .orderNo(record.getOrderNo())
            .status(status)
            .statusText(resolveRecordStatusText(status))
            .orderBonusCents(storeRecord ? null : orderBonus)
            .orderBonusText(storeRecord ? "" : "下单 " + formatCurrency(orderBonus) + resolveBonusSuffix(record.getOrderBonusPaid(), status))
            .deliveryBonusCents(storeRecord ? null : deliveryBonus)
            .deliveryBonusText(storeRecord ? "" : "提车 " + formatCurrency(deliveryBonus) + resolveDeliverySuffix(record, status))
            .totalBonusCents(storeRecord ? storeBonus : valueOrDefault(record.getTotalBonusCents(), orderBonus + deliveryBonus))
            .totalBonusText(formatCurrency(storeRecord ? storeBonus : valueOrDefault(record.getTotalBonusCents(), orderBonus + deliveryBonus)))
            .storeBonusCents(storeRecord ? storeBonus : null)
            .storeBonusText(storeRecord ? "加盟 " + formatCurrency(storeBonus) + resolveBonusSuffix(record.getBonusPaid(), status) : "")
            .build();
    }

    private AppReferralIncomeVO.ShareActionVO buildShareAction(DistUser user) {
        String promotionCode = defaultString(user.getPromotionCode());
        return AppReferralIncomeVO.ShareActionVO.builder()
            .buttonText("分享推广码 · 继续推介")
            .promotionCode(promotionCode)
            .shareTitle("使用我的推广码 " + promotionCode + " 了解购车福利")
            .build();
    }

    private List<DistReferralRecord> listReferralRecords(Long distUserId) {
        List<DistReferralRecord> records = distReferralRecordService.list(
            new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getReferrerId, distUserId)
                .orderByDesc(DistReferralRecord::getId)
                .last("limit 20")
        );
        return records != null ? records : Collections.emptyList();
    }

    private int countDeliveredCars(List<DistReferralRecord> records) {
        return (int) records.stream()
            .filter(record -> REFERRAL_TYPE_CAR.equals(record.getReferralType()))
            .filter(record -> "delivered".equals(record.getStatus())
                || "completed".equals(record.getStatus())
                || Integer.valueOf(1).equals(record.getDeliveryBonusPaid()))
            .count();
    }

    private int countSignedStores(List<DistReferralRecord> records) {
        return (int) records.stream()
            .filter(record -> REFERRAL_TYPE_STORE.equals(record.getReferralType()))
            .filter(record -> Integer.valueOf(1).equals(record.getStoreSigned()))
            .count();
    }

    private String resolveRecordStatus(DistReferralRecord record) {
        if (STATUS_CANCELLED.equals(record.getStatus())) {
            return STATUS_CANCELLED;
        }
        if (REFERRAL_TYPE_STORE.equals(record.getReferralType())) {
            return Integer.valueOf(1).equals(record.getStoreSigned()) ? "signed" : "pending_sign";
        }
        if ("delivered".equals(record.getStatus()) || "completed".equals(record.getStatus())
            || Integer.valueOf(1).equals(record.getDeliveryBonusPaid())) {
            return "delivered";
        }
        if (record.getOrderId() != null || "ordered".equals(record.getStatus())) {
            return "ordered";
        }
        return "pending_order";
    }

    private String resolveRecordStatusText(String status) {
        if ("delivered".equals(status)) {
            return "已提车";
        }
        if ("ordered".equals(status)) {
            return "待提车";
        }
        if ("pending_order".equals(status)) {
            return "待下单";
        }
        if ("signed".equals(status)) {
            return "已签约";
        }
        if ("pending_sign".equals(status)) {
            return "待签约";
        }
        if (STATUS_CANCELLED.equals(status)) {
            return "已取消";
        }
        return "进行中";
    }

    private String resolveDistributorStatusText(String status) {
        if ("effective".equals(status)) {
            return "有效";
        }
        if ("pending".equals(status)) {
            return "审核中";
        }
        if ("frozen".equals(status)) {
            return "冻结";
        }
        if ("expired".equals(status)) {
            return "已失效";
        }
        return "未激活";
    }

    private String resolveDistributorEffectiveText(String status) {
        if ("effective".equals(status)) {
            return "已激活";
        }
        if ("pending".equals(status)) {
            return "待审核";
        }
        return "未激活";
    }

    private String resolveClaimStatusText(String claimStatus) {
        if ("claimed".equals(claimStatus)) {
            return "已领取";
        }
        if ("claimable".equals(claimStatus)) {
            return "可领取";
        }
        return "达标后可领取";
    }

    private String resolveBonusSuffix(Integer paid, String status) {
        if (STATUS_CANCELLED.equals(status)) {
            return " 取消";
        }
        return Integer.valueOf(1).equals(paid) ? " ✓" : " 待";
    }

    private String resolveDeliverySuffix(DistReferralRecord record, String status) {
        if (STATUS_CANCELLED.equals(status)) {
            return " 取消";
        }
        if ("delivered".equals(status)) {
            return " ✓";
        }
        return Integer.valueOf(1).equals(record.getDeliveryBonusPaid()) ? " ✓" : " 待";
    }

    private long valueOrDefault(Long value, long defaultValue) {
        return value != null ? value : defaultValue;
    }

    private int valueOrDefault(Integer value, int defaultValue) {
        return value != null ? value : defaultValue;
    }

    private int firstNonNull(Integer value, int defaultValue) {
        return value != null ? value : defaultValue;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String defaultString(String value) {
        return value != null ? value : "";
    }

    private String defaultDisplay(String value) {
        return hasText(value) ? value : "--";
    }

    private String formatCurrency(long cents) {
        BigDecimal yuan = BigDecimal.valueOf(cents)
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
            .stripTrailingZeros();
        DecimalFormat format = new DecimalFormat("#,##0.##");
        return "¥" + format.format(yuan);
    }

    private static class RewardRule {
        private final long singleTotalCents;
        private final long orderPayCents;
        private final long deliverySupplement;
        private final long storeReferralBonus;
        private final int milestoneTarget;
        private final int orderPayDelayHrs;
        private final int deliveryDelayDays;

        private RewardRule(long singleTotalCents,
                           long orderPayCents,
                           long deliverySupplement,
                           long storeReferralBonus,
                           int milestoneTarget,
                           int orderPayDelayHrs,
                           int deliveryDelayDays) {
            this.singleTotalCents = singleTotalCents;
            this.orderPayCents = orderPayCents;
            this.deliverySupplement = deliverySupplement;
            this.storeReferralBonus = storeReferralBonus;
            this.milestoneTarget = milestoneTarget;
            this.orderPayDelayHrs = orderPayDelayHrs;
            this.deliveryDelayDays = deliveryDelayDays;
        }

        static RewardRule from(DistReferralReward reward) {
            return new RewardRule(
                reward != null && reward.getSingleTotalCents() != null
                    ? reward.getSingleTotalCents() : DEFAULT_SINGLE_TOTAL_CENTS,
                reward != null && reward.getOrderPayCents() != null
                    ? reward.getOrderPayCents() : DEFAULT_ORDER_PAY_CENTS,
                reward != null && reward.getDeliverySupplement() != null
                    ? reward.getDeliverySupplement() : DEFAULT_DELIVERY_SUPPLEMENT_CENTS,
                reward != null && reward.getStoreReferralBonus() != null
                    ? reward.getStoreReferralBonus() : DEFAULT_STORE_REFERRAL_BONUS_CENTS,
                reward != null && reward.getMilestoneTarget() != null
                    ? reward.getMilestoneTarget() : DEFAULT_MILESTONE_TARGET,
                reward != null && reward.getOrderPayDelayHrs() != null
                    ? reward.getOrderPayDelayHrs() : DEFAULT_ORDER_PAY_DELAY_HRS,
                reward != null && reward.getDeliveryDelayDays() != null
                    ? reward.getDeliveryDelayDays() : DEFAULT_DELIVERY_DELAY_DAYS
            );
        }
    }
}
