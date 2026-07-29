package com.ruoyi.backend.entity.vo;

import lombok.Data;

/**
 * 金融人员工作台概览。
 *
 * <p>所有统计均受当前登录人的金融任务范围约束；风险案件按案件去重，
 * 同一案件同时存在逾期、资料驳回或审批驳回时只计为一条风险案件。</p>
 */
@Data
public class FinanceCaseOverviewVO {
    private long totalCaseCount;
    private long materialReviewCount;
    private long approvalPendingCount;
    private long fundingPendingCount;
    private long overdueRepaymentCaseCount;
    private long rejectedMaterialCaseCount;
    private long rejectedCaseCount;
    private long riskCaseCount;
}
