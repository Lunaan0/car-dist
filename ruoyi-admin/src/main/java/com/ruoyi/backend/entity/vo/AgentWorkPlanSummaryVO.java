package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 当前代理工作计划概览的数据库聚合结果。 */
@Data
public class AgentWorkPlanSummaryVO {
    private Long today;
    private Long pendingReview;
    private Long pendingExecution;
    private Long inProgress;
    private Long completed;
    private Long overdue;
}
