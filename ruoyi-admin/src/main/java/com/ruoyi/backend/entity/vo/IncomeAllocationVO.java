package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

@Data
public class IncomeAllocationVO {
    private Long id;
    private Long orderId;
    private String orderNo;
    private String sourceType;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private Long storeId;
    private String roleLevel;
    private String benefitType;
    private Long defaultAmountCents;
    private Long adjustedAmountCents;
    private String allocationStatus;
    private String visibilityScope;
    private String settlementMode;
    private LocalDateTime eligibleTime;
    private Long batchId;
    private Long ledgerId;
    private String ruleVersion;
    private String adjustmentReason;
    private String adjustedBy;
    private LocalDateTime adjustedTime;
    private Date createTime;
}
