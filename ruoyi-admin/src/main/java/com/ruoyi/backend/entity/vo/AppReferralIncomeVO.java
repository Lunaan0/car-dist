package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 推广收益详情聚合数据")
public class AppReferralIncomeVO {

    @Schema(description = "用户收益资料卡")
    private ProfileCardVO profileCard;

    @ArraySchema(schema = @Schema(description = "身份切换标签", implementation = OwnerTypeTabVO.class))
    private List<OwnerTypeTabVO> ownerTypeTabs;

    @Schema(description = "里程碑进度")
    private MilestoneProgressVO milestoneProgress;

    @Schema(description = "购车推荐奖励规则")
    private CarRewardRuleVO carRewardRule;

    @Schema(description = "门店推荐奖励规则")
    private StoreRewardRuleVO storeRewardRule;

    @ArraySchema(schema = @Schema(description = "推荐记录", implementation = ReferralRecordVO.class))
    private List<ReferralRecordVO> referralRecords;

    @Schema(description = "分享动作配置")
    private ShareActionVO shareAction;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "推广收益用户资料卡")
    public static class ProfileCardVO {
        @Schema(description = "分销用户 ID", example = "8")
        private Long userId;
        @Schema(description = "用户昵称", example = "张三")
        private String username;
        @Schema(description = "专属推荐码", example = "LC0008")
        private String promotionCode;
        @Schema(description = "分销状态", example = "effective")
        private String distributorStatus;
        @Schema(description = "状态展示文案", example = "有效推广员")
        private String statusText;
        @Schema(description = "生效说明")
        private String effectiveText;
        @Schema(description = "资料描述")
        private String description;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "收益身份标签")
    public static class OwnerTypeTabVO {
        @Schema(description = "身份编码", example = "owner")
        private String code;
        @Schema(description = "标签标题", example = "车主")
        private String title;
        @Schema(description = "标签说明")
        private String description;
        @Schema(description = "是否选中", example = "true")
        private Boolean selected;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "推广里程碑进度")
    public static class MilestoneProgressVO {
        @Schema(description = "当前数量", example = "5")
        private Integer currentCount;
        @Schema(description = "目标数量", example = "10")
        private Integer targetCount;
        @Schema(description = "进度百分比", example = "50")
        private Integer progressPercent;
        @Schema(description = "进度展示文案", example = "已完成 5/10")
        private String progressText;
        @Schema(description = "是否达成", example = "false")
        private Boolean reached;
        @Schema(description = "领取状态", example = "pending")
        private String claimStatus;
        @Schema(description = "领取状态文案")
        private String claimStatusText;
        @Schema(description = "提示文案")
        private String tipText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "购车推荐奖励规则")
    public static class CarRewardRuleVO {
        @Schema(description = "单车总奖励，单位分", example = "100000")
        private Long singleTotalCents;
        @Schema(description = "单车总奖励展示文案", example = "1000.00")
        private String singleTotalText;
        @Schema(description = "下单奖励，单位分", example = "30000")
        private Long orderPayCents;
        @Schema(description = "下单奖励展示文案", example = "300.00")
        private String orderPayText;
        @Schema(description = "交付补贴，单位分", example = "70000")
        private Long deliverySupplement;
        @Schema(description = "交付补贴展示文案", example = "700.00")
        private String deliverySupplementText;
        @Schema(description = "下单奖励延迟小时数", example = "24")
        private Integer orderPayDelayHrs;
        @Schema(description = "交付奖励延迟天数", example = "7")
        private Integer deliveryDelayDays;
        @Schema(description = "下单奖励说明")
        private String orderPayDesc;
        @Schema(description = "交付奖励说明")
        private String deliveryDesc;
        @Schema(description = "合计奖励展示文案")
        private String totalText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "门店推荐奖励规则")
    public static class StoreRewardRuleVO {
        @Schema(description = "门店推荐奖励，单位分", example = "200000")
        private Long storeReferralBonus;
        @Schema(description = "门店推荐奖励展示文案", example = "2000.00")
        private String storeReferralBonusText;
        @Schema(description = "已推荐门店数量", example = "1")
        private Integer storeReferredCnt;
        @Schema(description = "规则说明")
        private String description;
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
        @Schema(description = "推荐类型文案", example = "推荐购车")
        private String referralTypeText;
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
        @Schema(description = "状态展示文案", example = "已下单")
        private String statusText;
        @Schema(description = "下单奖励，单位分", example = "30000")
        private Long orderBonusCents;
        @Schema(description = "下单奖励展示文案")
        private String orderBonusText;
        @Schema(description = "交付奖励，单位分", example = "70000")
        private Long deliveryBonusCents;
        @Schema(description = "交付奖励展示文案")
        private String deliveryBonusText;
        @Schema(description = "总奖励，单位分", example = "100000")
        private Long totalBonusCents;
        @Schema(description = "总奖励展示文案")
        private String totalBonusText;
        @Schema(description = "门店奖励，单位分", example = "200000")
        private Long storeBonusCents;
        @Schema(description = "门店奖励展示文案")
        private String storeBonusText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "分享动作配置")
    public static class ShareActionVO {
        @Schema(description = "按钮文案", example = "立即邀请")
        private String buttonText;
        @Schema(description = "专属推荐码", example = "LC0008")
        private String promotionCode;
        @Schema(description = "分享标题")
        private String shareTitle;
    }
}
