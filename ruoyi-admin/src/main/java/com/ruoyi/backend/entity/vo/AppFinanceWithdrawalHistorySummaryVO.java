package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 门店提现记录页的全量统计摘要，金额单位均为分。 */
@Data
public class AppFinanceWithdrawalHistorySummaryVO {

    private Long paidAmountCents;
    private Long applicationCount;
    private Long processingAmountCents;
}
