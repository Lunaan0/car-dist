package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 营销主管按推广链和平级截流规则可管理的成员。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "营销主管团队成员")
public class AppManagerTeamMemberVO {
    private Long userId;
    private String username;
    private String avatar;
    @Schema(description = "基础账号角色：owner/salesman")
    private String roleType;
    private Integer depth;
    private Long directBranchUserId;
    private String directBranchName;
    @Schema(description = "已支付订金且未取消的有效订单数")
    private Integer qualifiedOrderCount;
    private Integer directChildCount;
    private Boolean peerManagerStop;
}
