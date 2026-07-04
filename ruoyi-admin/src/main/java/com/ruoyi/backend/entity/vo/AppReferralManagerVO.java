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
@Schema(description = "App 营销主管页面聚合数据")
public class AppReferralManagerVO {

    @Schema(description = "顶部营销主管身份卡")
    private ManagerCardVO managerCard;

    @Schema(description = "晋升步骤状态")
    private PromotionProgressVO promotionProgress;

    @Schema(description = "团队概览")
    private TeamOverviewVO teamOverview;

    @ArraySchema(schema = @Schema(description = "直属团队成员分支列表", implementation = TeamMemberVO.class))
    private List<TeamMemberVO> teamMemberList;

    @Schema(description = "底部主按钮")
    private PrimaryActionVO primaryAction;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "营销主管身份卡")
    public static class ManagerCardVO {
        @Schema(description = "是否营销主管，1 是 0 否", example = "1")
        private Integer isMarketingMgr;
        @Schema(description = "营销主管状态", example = "effective")
        private String mgrStatus;
        @Schema(description = "状态文案", example = "已生效")
        private String statusText;
        @Schema(description = "已达标订单数", example = "3")
        private Integer mgrOrderCount;
        @Schema(description = "目标订单数", example = "3")
        private Integer mgrTargetCount;
        @Schema(description = "剩余达标单数", example = "0")
        private Integer remainingOrderCount;
        @Schema(description = "是否已签约，1 是 0 否", example = "1")
        private Integer contractSigned;
        @Schema(description = "单人管理奖，单位分", example = "100000")
        private Long managerBonusCents;
        @Schema(description = "单人管理奖文案", example = "1000元/人")
        private String managerBonusText;
        @Schema(description = "是否已达标", example = "true")
        private Boolean qualified;
        @Schema(description = "是否已正式生效", example = "true")
        private Boolean effective;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "晋升步骤状态")
    public static class PromotionProgressVO {
        @Schema(description = "是否达成第 1 步", example = "true")
        private Boolean step1Reached;
        @Schema(description = "是否完成第 2 步签约", example = "false")
        private Boolean step2Signed;
        @Schema(description = "是否完成第 3 步生效", example = "false")
        private Boolean step3Effective;
        @Schema(description = "当前步骤编码", example = "step2")
        private String currentStep;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "团队概览")
    public static class TeamOverviewVO {
        @Schema(description = "本月可结算管理奖，单位分", example = "1300000")
        private Long monthlyManagerBonusCents;
        @Schema(description = "本月可结算管理奖文案", example = "13000")
        private String monthlyManagerBonusText;
        @Schema(description = "全部团队人数", example = "14")
        private Integer teamTotalCount;
        @Schema(description = "直属团队人数", example = "4")
        private Integer directTeamCount;
        @Schema(description = "单人团队奖励规则，单位分", example = "100000")
        private Long teamRewardRuleCents;
        @Schema(description = "单人团队奖励规则文案", example = "1000元/人")
        private String teamRewardRuleText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "直属成员分支概览")
    public static class TeamMemberVO {
        @Schema(description = "成员用户 ID", example = "18")
        private Long userId;
        @Schema(description = "成员昵称", example = "赵先生")
        private String username;
        @Schema(description = "成员头像")
        private String avatar;
        @Schema(description = "角色类型", example = "owner")
        private String roleType;
        @Schema(description = "角色文案", example = "车主客户")
        private String roleText;
        @Schema(description = "成员达标订单数", example = "2")
        private Integer mgrOrderCount;
        @Schema(description = "该分支下级人数，不含本人", example = "3")
        private Integer subTeamCount;
        @Schema(description = "该分支可计入的管理奖，单位分", example = "400000")
        private Long branchRewardCents;
        @Schema(description = "该分支奖励文案", example = "+4000")
        private String branchRewardText;
        @Schema(description = "是否平级截止", example = "false")
        private Boolean peerManagerStop;
        @Schema(description = "平级截止提示文案", example = "平级=截止")
        private String peerManagerStopText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "页面主操作按钮")
    public static class PrimaryActionVO {
        @Schema(description = "按钮编码", example = "contact_store_sign")
        private String code;
        @Schema(description = "按钮文案", example = "联系门店·申请签约")
        private String text;
        @Schema(description = "是否可点击", example = "true")
        private Boolean enabled;
    }
}
