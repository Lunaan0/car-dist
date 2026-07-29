package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 财务期间核对结果：业务营收与各现金台账状态必须使用同一期间口径。 */
@Data
public class FinanceReconciliationVO {
    private String periodLabel;
    private BigDecimal businessRevenueYuan;
    private Long cashExpenseCents;
    private Long availableAmountCents;
    private Long settlingAmountCents;
    private Long settledAmountCents;
    private Long withdrawingAmountCents;
    private Long withdrawnAmountCents;
    private Long reversedAmountCents;
    private Long ledgerCount;
    private Long reversedLedgerCount;
}
