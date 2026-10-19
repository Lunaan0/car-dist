package com.ruoyi.server.entity.vo;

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
        @Schema(description = "头像对象键；客户端展示前需通过对象存储读取接口获取地址")
        private String avatar;
        @Schema(description = "手机号", example = "13800138000")
        private String phone;
        @Schema(description = "角色类型", example = "owner")
        private String roleType;
        @Schema(description = "专属推荐码", example = "LC0008")
        private String promotionCode;
        @Schema(description = "是否具备生成和使用推广码的有效资格")
        private Boolean canPromote;
        @Schema(description = "推广资格办理状态：deposit_required/contract_required/active/unavailable", example = "contract_required")
        private String promotionActivationState;
        @Schema(description = "当前推广资格对应的定金订单；待签约时用于定位签约中心合同")
        private Long qualificationOrderId;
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
        @Schema(description = "当前流程节点代码，0 在线下单至 9 提车归档", example = "2")
        private Integer currentStep;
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
        @Schema(description = "提醒数据对应的最后一笔已完成汽车订单 ID；为空表示当前没有已完成车辆")
        private Long vehicleOrderId;
        @Schema(description = "最后一笔汽车订单付款方式：full 全款，loan 贷款，free_car 免费车（仅赠车订单）")
        private String paymentType;
        @Schema(description = "下次还款日期")
        private LocalDate nextPaymentDate;
        @Schema(description = "下次应还金额，单位分")
        private Long nextPaymentAmountCents;
        @Schema(description = "月供收款方：bank 银行，company 公司")
        private String repaymentRecipientType;
        @Schema(description = "贷款机构")
        private String repaymentInstitutionName;
        @Schema(description = "贷款总期数")
        private Integer repaymentTotalPeriods;
        @Schema(description = "金融档案状态")
        private String financeStatus;
        @Schema(description = "预计放款日期")
        private LocalDate expectedFundingDate;
        @Schema(description = "当前行驶里程，单位公里")
        private Integer currentMileageKm;
        @Schema(description = "保养剩余公里数", example = "3000")
        private Integer maintenanceRemainingKm;
        @Schema(description = "下次保养里程，单位公里")
        private Integer nextMaintenanceMileageKm;
        @Schema(description = "保险到期日期")
        private LocalDate insuranceExpireDate;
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
        @Schema(description = "当前奖励方案可计入的里程碑数量；贷款抵扣占用的权益不会重复计入", example = "2")
        private Integer milestoneProgressCount;
        @Schema(description = "已被月供抵扣申请或付款占用的推荐权益数量", example = "1")
        private Integer occupiedMonthlyOffsetCount;
        @Schema(description = "里程碑类型：clear_loan 表示申请贷款结清", example = "clear_loan")
        private String milestoneType;
        @Schema(description = "累计收益，单位分", example = "120000")
        private Long totalIncomeCents;
        @Schema(description = "可提现收益，单位分", example = "80000")
        private Long availableIncomeCents;
        @Schema(description = "单车总奖励，单位分", example = "100000")
        private Long singleTotalCents;
        @Schema(description = "下单奖励，单位分", example = "30000")
        private Long orderPayCents;
        @Schema(description = "交付补贴，单位分", example = "70000")
        private Long deliverySupplement;
        @Schema(description = "门店推荐奖励，单位分", example = "200000")
        private Long storeReferralBonus;
        @Schema(description = "当前后台配置的营销主管管理奖，单位分", example = "50000")
        private Long managerBonusCents;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "营销经理卡片")
    public static class MarketingManagerCardVO {
        @Schema(description = "是否营销经理", example = "true")
        private Boolean isMarketingMgr;
        @Schema(description = "经理状态", example = "active")
        private String mgrStatus;
        @Schema(description = "经理订单数量", example = "3")
        private Integer mgrOrderCount;
        @Schema(description = "经理目标订单数", example = "10")
        private Integer mgrTargetCount;
        @Schema(description = "合同是否已签署", example = "true")
        private Boolean contractSigned;
        @Schema(description = "当前后台配置的营销主管管理奖，单位分", example = "50000")
        private Long managerBonusCents;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "门店合同卡片")
    public static class StoreContractCardVO {
        @Schema(description = "业主类型", example = "store")
        private String ownerType;
        @Schema(description = "合同是否已签署", example = "true")
        private Boolean contractSigned;
        @Schema(description = "经理合同编号")
        private String mgrContractNo;
        @Schema(description = "经理合同地址")
        private String mgrContractUrl;
    }

}
