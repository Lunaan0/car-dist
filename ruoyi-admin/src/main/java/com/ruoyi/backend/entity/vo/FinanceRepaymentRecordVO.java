package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class FinanceRepaymentRecordVO {
    private Long id;
    private Integer periodNo;
    private LocalDate dueDate;
    private Long dueAmountCents;
    private Long discountCents;
    private Long actualPaidCents;
    private LocalDateTime paidTime;
    private String status;
    private String remark;
}
