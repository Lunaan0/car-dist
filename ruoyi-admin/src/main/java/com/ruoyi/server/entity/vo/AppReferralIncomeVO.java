package com.ruoyi.server.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 推广收益原始业务数据")
public class AppReferralIncomeVO {

    @Schema(description = "当前用户是否可生成和使用车主推广码")
    private Boolean canPromote;

    @Schema(description = "推广资格阶段：deposit_required/contract_required/active/unavailable")
    private String promotionActivationState;

    @Schema(description = "当前推广资格对应的购车订单 ID")
    private Long qualificationOrderId;

    @Schema(description = "下一笔推荐订单预计奖励模式：CASH/LOAN_OFFSET")
    private String rewardMode;

    @Schema(description = "贷款权益与结清工单状态")
    private LoanBenefitStatusVO loanBenefitStatus;

    @Schema(description = "用户收益资料卡")
    private ProfileCardVO profileCard;

    @Schema(description = "全部推荐记录数量", example = "28")
    private Integer referralRecordCount;

    @Schema(description = "车辆推广进度（已建立推荐关系，与成功交付里程碑分开统计）")
    private PromotionProgressVO promotionProgress;

    @Schema(description = "累计推广收益，单位分", example = "1580000")
    private Long totalIncomeCents;

    @Schema(description = "里程碑进度")
    private MilestoneProgressVO milestoneProgress;

    @Schema(description = "购车推荐奖励规则")
    private CarRewardRuleVO carRewardRule;

    @Schema(description = "门店推荐奖励规则")
    private StoreRewardRuleVO storeRewardRule;

    /** V3 收益方案；旧规则用户为空，避免破坏现有 V2 字段。 */
    private ProgramVO program;

    /** V3 推广现金钱包。 */
    private WalletVO wallet;

    /** V3 免费车兑换状态。 */
    private RedemptionVO redemption;

    /** 当前账号可见页签，例如 personal、team。 */
    private List<String> tabs;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProgramVO {
        private Boolean eligible;
        private Long qualificationOrderId;
        private String rewardMode;
        private List<String> availableModes;
        private Boolean modeLocked;
        private Boolean canConvertFreeCarToCash;
        @Schema(description = "免费全款车模式下已完成有效交车的推荐数量", example = "6")
        private Integer freeCarProgress;
        @Schema(description = "免费全款车目标剩余有效交车数量，达到目标后为0", example = "4")
        private Integer freeCarRemainingCount;
        @Schema(description = "不能将免费全款车转换为奖励金时的具体原因")
        private String conversionRejectReason;
        private String lockReason;
        private Integer revision;
        private String ruleVersion;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WalletVO {
        private Long frozenAmountCents;
        /** 已满足业务条件、等待财务创建或完成结算单的金额。 */
        private Long awaitingSettlementAmountCents;
        private Long settlingAmountCents;
        private Long pendingFinanceAmountCents;
        /** 财务付款后的可提现金额。 */
        private Long withdrawableAmountCents;
        private Long settledTotalAmountCents;
        /** @deprecated 兼容旧客户端，等同于 withdrawableAmountCents。 */
        private Long availableAmountCents;
        private Long withdrawingAmountCents;
        private Long withdrawnAmountCents;
        private Long totalAmountCents;
        private Long withdrawThresholdCents;
        private AppUserBankCardVO bankCard;
        private Boolean hasPendingWithdrawal;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RedemptionVO {
        private Long id;
        private String applicationNo;
        private String status;
        private String statusText;
        /** 用户取得资格后自主创建的免费全款车订单。 */
        private Long giftOrderId;
        private Long storeId;
        private String storeName;
        private String applicantName;
        private String applicantPhone;
        private Long subsidyCapCents;
        private LocalDateTime qualifiedTime;
        private String rejectReason;
        private LocalDateTime codeExpireTime;
        /** 门店核验动态码的时间；明文动态码只在生成接口中返回，不进入收益汇总。 */
        private LocalDateTime verifiedTime;
        private Boolean canApply;
        private Boolean canShowCode;
        private Boolean canPurchase;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "车辆推广进度")
    public static class PromotionProgressVO {
        @Schema(description = "已建立的车辆推荐数量", example = "1")
        private Integer referralCount;
        @Schema(description = "里程碑兼容数量，现与有效车辆推荐数量一致；交付数量请读取权益状态", example = "1")
        private Integer deliveredCount;
        @Schema(description = "里程碑目标数量", example = "10")
        private Integer targetCount;
        @Schema(description = "已建立推荐关系进度百分比", example = "10")
        private Integer referralProgressPercent;
        @Schema(description = "里程碑进度百分比（与有效车辆推荐数量一致）", example = "10")
        private Integer milestoneProgressPercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "推广用户原始身份")
    public static class ProfileCardVO {
        @Schema(description = "分销用户 ID", example = "8")
        private Long userId;
        @Schema(description = "用户昵称", example = "张三")
        private String username;
        @Schema(description = "专属推荐码", example = "LC0008")
        private String promotionCode;
        @Schema(description = "分销状态", example = "effective")
        private String distributorStatus;
        @Schema(description = "车主类型", example = "good_credit_delivered")
        private String ownerType;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "推广里程碑原始进度")
    public static class MilestoneProgressVO {
        @Schema(description = "当前里程碑进度数量；V2贷款结清口径会扣除已被月供抵扣占用的订单", example = "5")
        private Integer currentCount;
        @Schema(description = "目标数量", example = "10")
        private Integer targetCount;
        @Schema(description = "已付定金但尚未交车的待生效数量")
        private Integer pendingCount;
        @Schema(description = "领取状态", example = "pending")
        private String claimStatus;
        @Schema(description = "里程碑类型 clear_loan/free_car/cash_only")
        private String milestoneType;
        @Schema(description = "适用车辆价格上限，单位分")
        private Long carPriceLimitCents;
        @Schema(description = "是否仅有一次里程碑机会")
        private Boolean usedOnce;
        @Schema(description = "当前是否可以提交整车贷款结清申请")
        private Boolean canApplySettlement;
        @Schema(description = "达成后的奖励模式 cash_only/continue")
        private String postMilestoneMode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "购车推荐奖励规则")
    public static class CarRewardRuleVO {
        @Schema(description = "单车总奖励，单位分", example = "100000")
        private Long singleTotalCents;
        @Schema(description = "下单奖励，单位分", example = "30000")
        private Long orderPayCents;
        @Schema(description = "交付补贴，单位分", example = "70000")
        private Long deliverySupplementCents;
        @Schema(description = "下单奖励延迟小时数", example = "24")
        private Integer orderPayDelayHours;
        @Schema(description = "交付奖励延迟天数", example = "7")
        private Integer deliveryDelayDays;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "门店推荐奖励规则")
    public static class StoreRewardRuleVO {
        @Schema(description = "门店推荐奖励，单位分", example = "200000")
        private Long storeReferralBonusCents;
        @Schema(description = "已推荐门店数量", example = "1")
        private Integer storeReferredCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "推广记录")
    public static class ReferralRecordVO {
        @Schema(description = "记录 ID", example = "10001")
        private Long id;
        @Schema(description = "推荐类型", example = "car")
        private String referralType;
        @Schema(description = "被推荐人名称", example = "王五")
        private String refereeName;
        @Schema(description = "推荐目标名称", example = "灵创 A01")
        private String targetName;
        @Schema(description = "关联订单 ID", example = "20001")
        private Long orderId;
        @Schema(description = "关联订单编号", example = "CO202607030001")
        private String orderNo;
        @Schema(description = "记录状态", example = "ordered")
        private String status;
        @Schema(description = "下单奖励，单位分", example = "30000")
        private Long orderBonusCents;
        @Schema(description = "下单奖励是否已发放")
        private Boolean orderBonusPaid;
        @Schema(description = "交付奖励，单位分", example = "70000")
        private Long deliveryBonusCents;
        @Schema(description = "交付奖励是否已发放")
        private Boolean deliveryBonusPaid;
        @Schema(description = "总奖励，单位分", example = "100000")
        private Long totalBonusCents;
        @Schema(description = "待交车解冻奖励，单位分")
        private Long pendingRewardCents;
        @Schema(description = "当前可提现奖励，单位分")
        private Long withdrawableRewardCents;
        @Schema(description = "已结算奖励，单位分")
        private Long settledRewardCents;
        @Schema(description = "全部奖励是否已发放")
        private Boolean bonusPaid;
        @Schema(description = "门店奖励，单位分", example = "200000")
        private Long storeBonusCents;
        @Schema(description = "结算状态 pending/partial/settled/reversed/cancelled")
        private String settleStatus;
        @Schema(description = "该推荐订单冻结的奖励模式")
        private String rewardMode;
        private String ruleVersion;
        private String benefitStatus;
        @Schema(description = "当前是否可以提交一期月供抵扣申请")
        private Boolean canApplyMonthlyOffset;
        @Schema(description = "最近一次金融审核驳回原因")
        private String benefitRejectReason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "车主贷款推荐权益状态")
    public static class LoanBenefitStatusVO {
        private Long activeLoanOrderId;
        private String activeLoanInstitution;
        private Long remainingPrincipalCents;
        private Integer pendingDeliveryBenefits;
        private Integer claimableBenefits;
        private Integer reviewPendingBenefits;
        private Integer financePendingBenefits;
        @Schema(description = "已扣除月供抵扣占用权益后的可用贷款结清推荐订单数量")
        private Integer validMilestoneCount;
        @Schema(description = "已申请、已办理月供抵扣或并入结清、当前占用结清累计额度的推荐订单数")
        private Integer occupiedMonthlyOffsetCount;
        private Long settlementCaseId;
        private String settlementStatus;
        private Boolean settlementLifetimeUsed;
    }
}
