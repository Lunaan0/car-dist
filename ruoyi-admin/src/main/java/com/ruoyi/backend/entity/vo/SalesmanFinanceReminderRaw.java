package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;

/** 业务员金融跟进所需的原始字段，不返回审批、放款和金融资料。 */
@Data
public class SalesmanFinanceReminderRaw {
    private Long id;
    private Long orderId;
    private String status;
    private Long monthlyPaymentCents;
    private LocalDate firstRepaymentDate;
}
