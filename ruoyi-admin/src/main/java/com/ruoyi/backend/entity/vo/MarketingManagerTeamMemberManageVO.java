package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 后台营销主管团队成员的脱敏摘要。 */
@Data
public class MarketingManagerTeamMemberManageVO {
    private Long userId;
    private String username;
    private String roleType;
    private Integer depth;
    private String directBranchName;
    private Integer qualifiedOrderCount;
    private Integer directChildCount;
    private Boolean peerManagerStop;
}
