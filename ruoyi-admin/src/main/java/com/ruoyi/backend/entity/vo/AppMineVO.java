package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 我的页面聚合数据")
public class AppMineVO {

    @Schema(description = "用户卡片")
    private UserCardVO userCard;

    @Schema(description = "订单跟踪卡片")
    private OrderTrackingVO orderTracking;

    @Schema(description = "提醒信息")
    private AlertsVO alerts;

    @Schema(description = "推广进度")
    private ReferralProgressVO referralProgress;

    @Schema(description = "营销经理卡片")
    private MarketingManagerCardVO marketingManagerCard;

    @Schema(description = "门店合同卡片")
    private StoreContractCardVO storeContractCard;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "我的页面用户卡片")
    public static class UserCardVO {
        @Schema(description = "分销用户 ID", example = "8")
        private Long id;
        @Schema(description = "用户昵称", example = "张三")
        private String username;
        @Schema(description = "头像地址")
        private String avatar;
        @Schema(description = "手机号", example = "13800138000")
        private String phone;
        @Schema(description = "角色类型", example = "owner")
        private String roleType;
        @Schema(description = "角色展示文案", example = "车主")
        private String roleText;
        @Schema(description = "专属推荐码", example = "LC0008")
        private String promotionCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "我的页面订单跟踪卡片")
    public static class OrderTrackingVO {
        @Schema(description = "订单 ID", example = "10001")
        private Long orderId;
        @Schema(description = "订单编号", example = "CO202607030001")
        private String orderNo;
        @Schema(description = "车型名称", example = "灵创 A01")
        private String modelName;
        @Schema(description = "配置版本名称", example = "智驾 Pro 版")
        private String variantName;
        @Schema(description = "车辆图片地址")
        private String imagePath;
        @Schema(description = "当前流程节点", example = "待交付")
        private String currentStep;
        @Schema(description = "预计完成天数", example = "7")
        private Integer estimatedFinishDays;
        @Schema(description = "跟进人名称", example = "李经理")
        private String followerName;
        @Schema(description = "支付方式", example = "loan")
        private String paymentType;
        @Schema(description = "订单状态", example = "ordered")
        private String orderStatus;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "我的页面提醒信息")
    public static class AlertsVO {
        @Schema(description = "下次还款日期")
        private LocalDate nextPaymentDate;
        @Schema(description = "保养剩余公里数", example = "3000")
        private Integer maintenanceRemainingKm;
        @Schema(description = "保险到期剩余天数", example = "30")
        private Integer insuranceExpireDays;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "我的页面推广进度")
    public static class ReferralProgressVO {
        @Schema(description = "推荐购车数量", example = "5")
        private Integer carReferralCnt;
        @Schema(description = "推荐购车已交付数量", example = "2")
        private Integer carDeliveredCnt;
        @Schema(description = "推荐门店数量", example = "1")
        private Integer storeReferredCnt;
        @Schema(description = "里程碑目标数量", example = "10")
        private Integer milestoneTarget;
        @Schema(description = "当前进度数量", example = "5")
        private Integer progressCurrentCount;
        @Schema(description = "进度百分比", example = "50")
        private Integer progressPercent;
        @Schema(description = "进度文案", example = "已完成 5/10")
        private String progressText;
        @Schema(description = "里程碑文案")
        private String milestoneText;
        @Schema(description = "累计收益，单位分", example = "120000")
        private Long totalIncomeCents;
        @Schema(description = "可提现收益，单位分", example = "80000")
        private Long availableIncomeCents;
        @Schema(description = "累计收益展示文案", example = "1200.00")
        private String totalIncomeText;
        @Schema(description = "可提现收益展示文案", example = "800.00")
        private String availableIncomeText;
        @Schema(description = "单车总奖励，单位分", example = "100000")
        private Long singleTotalCents;
        @Schema(description = "下单奖励，单位分", example = "30000")
        private Long orderPayCents;
        @Schema(description = "交付补贴，单位分", example = "70000")
        private Long deliverySupplement;
        @Schema(description = "门店推荐奖励，单位分", example = "200000")
        private Long storeReferralBonus;
        @Schema(description = "经理奖励，单位分", example = "50000")
        private Long managerBonusCents;
        @Schema(description = "单车奖励展示文案")
        private String singleRewardText;
        @Schema(description = "下单奖励展示文案")
        private String orderRewardText;
        @Schema(description = "交付奖励展示文案")
        private String deliveryRewardText;
        @Schema(description = "门店奖励展示文案")
        private String storeRewardText;
        @Schema(description = "经理奖励展示文案")
        private String managerBonusText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "营销经理卡片")
    public static class MarketingManagerCardVO {
        @Schema(description = "是否营销经理，1 是 0 否", example = "1")
        private Integer isMarketingMgr;
        @Schema(description = "经理状态", example = "active")
        private String mgrStatus;
        @Schema(description = "经理订单数量", example = "3")
        private Integer mgrOrderCount;
        @Schema(description = "经理目标订单数", example = "10")
        private Integer mgrTargetCount;
        @Schema(description = "合同是否已签署，1 是 0 否", example = "1")
        private Integer contractSigned;
        @Schema(description = "状态展示文案")
        private String statusText;
        @Schema(description = "进度展示文案")
        private String progressText;
        @Schema(description = "经理奖励，单位分", example = "50000")
        private Long managerBonusCents;
        @Schema(description = "经理奖励展示文案")
        private String managerBonusText;
        @Schema(description = "操作按钮文案")
        private String actionText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "门店合同卡片")
    public static class StoreContractCardVO {
        @Schema(description = "业主类型", example = "store")
        private String ownerType;
        @Schema(description = "合同是否已签署，1 是 0 否", example = "1")
        private Integer contractSigned;
        @Schema(description = "经理合同编号")
        private String mgrContractNo;
        @Schema(description = "经理合同地址")
        private String mgrContractUrl;
        @Schema(description = "状态展示文案")
        private String statusText;
        @Schema(description = "操作按钮文案")
        private String actionText;
    }
}
