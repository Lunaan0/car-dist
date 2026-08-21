package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 已生效营销主管详情，包含当前资格、任职、合同及团队摘要。 */
@Data
public class MarketingManagerDetailVO extends MarketingManagerRosterVO {
    private Integer qualifiedOrderCount;
    private Integer targetOrderCount;
    private Long monthlyManagerBonusCents;
    private Integer rewardEligibleCount;
    private String employmentStatus;
}
