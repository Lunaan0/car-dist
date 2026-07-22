package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;

/** 业务员保险跟进所需的原始字段，不返回保单附件和保障快照。 */
@Data
public class SalesmanInsuranceReminderRaw {
    private Long id;
    private Long orderId;
    private String policyNo;
    private String insurerName;
    private String productName;
    private String insuranceType;
    private String status;
    private LocalDate effectiveDate;
    private LocalDate expiryDate;
    private Long premiumCents;
}
