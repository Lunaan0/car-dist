package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;

/** 财务结算单管理视图。 */
@Data
public class FinanceSettlementVO {

    private Long id;
    private String settlementNo;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private String ledgerType;
    private Long totalAmountCents;
    private Long grossAmountCents;
    private Long computedTaxCents;
    private Long taxAdjustmentCents;
    private Long finalTaxCents;
    private Long netAmountCents;
    private String taxRuleSnapshotJson;
    private Long taxReviewVersion;
    private Integer ledgerCount;
    private String settlementStatus;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private String confirmedBy;
    private LocalDateTime confirmedTime;
    private String paidBy;
    private LocalDateTime paidTime;
    private String paymentVoucherNo;
    private String paymentChannel;
    private String remark;
    private Date createTime;
}
