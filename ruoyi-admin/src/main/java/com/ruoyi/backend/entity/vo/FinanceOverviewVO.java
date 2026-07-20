package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 财务部首页的现金口径汇总，全部金额均以分返回。 */
@Data
public class FinanceOverviewVO {
    private Long ledgerCount;
    private Long availableAmountCents;
    private Long settlingAmountCents;
    private Long settledAmountCents;
    private Long withdrawnAmountCents;
    private Long pendingSettlementCount;
    private Long pendingWithdrawalCount;
    private Long equityGrantCount;
    private BigDecimal totalRevenueYuan;
    private BigDecimal cashExpenseYuan;
    private BigDecimal cashNetRevenueYuan;
    private String cashCaliberRemark;
}
