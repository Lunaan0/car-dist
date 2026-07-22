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
        @Schema(description = "已达标订单数", example = "3")
        private Integer mgrOrderCount;
        @Schema(description = "目标订单数", example = "3")
        private Integer mgrTargetCount;
        @Schema(description = "是否已签约")
        private Boolean contractSigned;
        @Schema(description = "单人管理奖，单位分", example = "100000")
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
        @Schema(description = "是否平级截止", example = "false")
        private Boolean peerManagerStop;
    }
}
