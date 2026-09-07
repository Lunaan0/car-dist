package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 代理角色端只返回月度汇总，不包含任何底层订单标识。 */
@Data
public class MonthlyDividendVO {
    private Long id;
    private String batchNo;
    private LocalDate periodMonth;
    private String roleLevel;
    private Integer orderCount;
    private Long grossAmountCents;
    private Long finalTaxCents;
    private Long netAmountCents;
    private String itemStatus;
    private LocalDateTime settledTime;
}
