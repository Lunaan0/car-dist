package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * App 推广收益详情页聚合返回 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppReferralIncomeVO {

    private ProfileCardVO profileCard;
    private List<OwnerTypeTabVO> ownerTypeTabs;
    private MilestoneProgressVO milestoneProgress;
    private CarRewardRuleVO carRewardRule;
    private StoreRewardRuleVO storeRewardRule;
    private List<ReferralRecordVO> referralRecords;
    private ShareActionVO shareAction;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileCardVO {
        private Long userId;
        private String username;
        private String promotionCode;
        private String distributorStatus;
        private String statusText;
        private String effectiveText;
        private String description;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnerTypeTabVO {
        private String code;
        private String title;
        private String description;
        private Boolean selected;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MilestoneProgressVO {
        private Integer currentCount;
        private Integer targetCount;
        private Integer progressPercent;
        private String progressText;
        private Boolean reached;
        private String claimStatus;
        private String claimStatusText;
        private String tipText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CarRewardRuleVO {
        private Long singleTotalCents;
        private String singleTotalText;
        private Long orderPayCents;
        private String orderPayText;
        private Long deliverySupplement;
        private String deliverySupplementText;
        private Integer orderPayDelayHrs;
        private Integer deliveryDelayDays;
        private String orderPayDesc;
        private String deliveryDesc;
        private String totalText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StoreRewardRuleVO {
        private Long storeReferralBonus;
        private String storeReferralBonusText;
        private Integer storeReferredCnt;
        private String description;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReferralRecordVO {
        private Long id;
        private String referralType;
        private String referralTypeText;
        private String refereeName;
        private String targetName;
        private Long orderId;
        private String orderNo;
        private String status;
        private String statusText;
        private Long orderBonusCents;
        private String orderBonusText;
        private Long deliveryBonusCents;
        private String deliveryBonusText;
        private Long totalBonusCents;
        private String totalBonusText;
        private Long storeBonusCents;
        private String storeBonusText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ShareActionVO {
        private String buttonText;
        private String promotionCode;
        private String shareTitle;
    }
}
