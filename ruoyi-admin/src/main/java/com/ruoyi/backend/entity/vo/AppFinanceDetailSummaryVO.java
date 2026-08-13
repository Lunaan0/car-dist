package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 门店收益明细筛选结果的金额汇总，金额单位均为分。 */
@Data
public class AppFinanceDetailSummaryVO {

    private Long totalIncomeCents;
    private Long totalExpenseCents;
}
