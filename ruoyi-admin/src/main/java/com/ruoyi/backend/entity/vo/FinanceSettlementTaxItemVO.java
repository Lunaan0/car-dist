package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 结算单逐笔核税展示数据。 */
@Data
public class FinanceSettlementTaxItemVO {
    private Long id;
    private Long settlementId;
    private Long ledgerId;
    private String ledgerNo;
    private String sourceNo;
    private String sourceType;
    private String sourceTypeLabel;
    private String sourceSummary;
    private String beneficiaryName;
    private Long grossAmountCents;
    private Long suggestedTaxCents;
    private Long taxAmountCents;
    private Long netAmountCents;
    private Boolean manuallyAdjusted;
    private String adjustmentReason;
    private String adjustedBy;
    private LocalDateTime adjustedTime;
    private String ledgerStatus;
    private LocalDateTime occurredTime;
}
