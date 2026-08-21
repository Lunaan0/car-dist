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

    @Schema(description = "团队概览")
    private TeamOverviewVO teamOverview;

    @ArraySchema(schema = @Schema(description = "直属团队成员分支列表", implementation = TeamMemberVO.class))
    private List<TeamMemberVO> teamMemberList;

    @Schema(description = "营销主管晋升进度，供 App 按实际资格、门店审核和任职状态展示")
    private PromotionProgressVO promotionProgress;

    @Schema(description = "当前阶段允许执行的主操作")
    private PrimaryActionVO primaryAction;

    @Schema(description = "所选门店、门店审核、合作协议和业务员开通状态")
    private AppMarketingManagerApplicationVO storeApplication;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "营销主管身份卡")
    public static class ManagerCardVO {
        @Schema(description = "是否营销主管")
        private Boolean isMarketingMgr;
        @Schema(description = "营销主管状态", example = "effective")
        private String mgrStatus;
        @Schema(description = "已支付订金的有效订单数；字段名为兼容旧前端保留", example = "3")
        private Integer mgrOrderCount;
        @Schema(description = "目标有效订单数；字段名为兼容旧前端保留", example = "3")
        private Integer mgrTargetCount;
        @Schema(description = "是否已签约")
        private Boolean contractSigned;
        @Schema(description = "每笔有效订单的团队管理奖，单位分", example = "100000")
        private Long managerBonusCents;
        @Schema(description = "是否已正式生效", example = "true")
        private Boolean effective;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "团队概览")
    public static class TeamOverviewVO {
        @Schema(description = "本月可结算管理奖，单位分", example = "1300000")
        private Long monthlyManagerBonusCents;
        @Schema(description = "全部团队人数", example = "14")
        private Integer teamTotalCount;
        @Schema(description = "直属团队人数", example = "4")
        private Integer directTeamCount;
        @Schema(description = "按平级截流规则计算的当前可计奖团队人数", example = "13")
        private Integer rewardEligibleCount;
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
        @Schema(description = "成员达标订单数", example = "2")
        private Integer mgrOrderCount;
        @Schema(description = "该分支下级人数，不含本人", example = "3")
        private Integer subTeamCount;
        @Schema(description = "该分支可计入的管理奖，单位分", example = "400000")
        private Long branchRewardCents;
        @Schema(description = "该直属分支本月实际可用或已结算的管理奖，单位分", example = "400000")
        private Long branchMonthlyManagerBonusCents;
        @Schema(description = "是否平级截止", example = "false")
        private Boolean peerManagerStop;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "营销主管晋升三步状态")
    public static class PromotionProgressVO {
        @Schema(description = "已达到目标有效订单数；全款和贷款订单均在支付订金后计入")
        private Boolean step1Reached;
        @Schema(description = "门店合作协议已经签署")
        private Boolean step2Signed;
        @Schema(description = "所选门店已经审核通过；旧 step2Signed 字段同步返回该值")
        private Boolean step2StoreApproved;
        @Schema(description = "营销主管劳务合作协议已经签署")
        private Boolean step3ContractSigned;
        @Schema(description = "已绑定门店正式员工关系并正式生效")
        private Boolean step3Effective;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "营销主管当前可执行主操作")
    public static class PrimaryActionVO {
        @Schema(description = "操作编码：keep_promoting/choose_store/wait_store_review/sign_contract/manage_team")
        private String action;
        @Schema(description = "按钮文案")
        private String text;
    }
}
