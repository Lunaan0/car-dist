package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 营销主管后台统计计数。 */
@Data
public class MarketingManagerSummaryVO {
    private Long pendingReviewCount;
    private Long pendingContractCount;
    private Long effectiveCount;
    private Long rejectedCount;
    private Long applicationCount;
}
