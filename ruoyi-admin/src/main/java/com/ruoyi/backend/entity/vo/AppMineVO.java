package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * "我的"页面聚合返回 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppMineVO {

    private UserCardVO userCard;
    private OrderTrackingVO orderTracking;
    private AlertsVO alerts;
    private ReferralProgressVO referralProgress;
    private MarketingManagerCardVO marketingManagerCard;
    private StoreContractCardVO storeContractCard;
//    private List<QuickActionVO> quickActions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserCardVO {
        private Long id;
        private String username;
        private String avatar;
        private String phone;
        private String roleType;
        private String roleText;
        private String promotionCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderTrackingVO {
        private Long orderId;
        private String orderNo;
        private String modelName;
        private String variantName;
        private String imagePath;
        private String currentStep;
        private Integer estimatedFinishDays;
        private String followerName;
        private String paymentType;
        private String orderStatus;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AlertsVO {
        private LocalDate nextPaymentDate;
        private Integer maintenanceRemainingKm;
        private Integer insuranceExpireDays;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReferralProgressVO {
        private Integer carReferralCnt;
        private Integer carDeliveredCnt;
        private Integer storeReferredCnt;
        private Integer milestoneTarget;
        private Integer progressCurrentCount;
        private Integer progressPercent;
        private String progressText;
        private String milestoneText;
        private Long totalIncomeCents;
        private Long availableIncomeCents;
        private String totalIncomeText;
        private String availableIncomeText;
        private Long singleTotalCents;
        private Long orderPayCents;
        private Long deliverySupplement;
        private Long storeReferralBonus;
        private Long managerBonusCents;
        private String singleRewardText;
        private String orderRewardText;
        private String deliveryRewardText;
        private String storeRewardText;
        private String managerBonusText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MarketingManagerCardVO {
        private Integer isMarketingMgr;
        private String mgrStatus;
        private Integer mgrOrderCount;
        private Integer mgrTargetCount;
        private Integer contractSigned;
        private String statusText;
        private String progressText;
        private Long managerBonusCents;
        private String managerBonusText;
        private String actionText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StoreContractCardVO {
        private String ownerType;
        private Integer contractSigned;
        private String mgrContractNo;
        private String mgrContractUrl;
        private String statusText;
        private String actionText;
    }

//    @Data
//    @Builder
//    @NoArgsConstructor
//    @AllArgsConstructor
//    public static class QuickActionVO {
//        private String code;
//        private String title;
//        private Boolean enabled;
//        private String badge;
//    }
}
