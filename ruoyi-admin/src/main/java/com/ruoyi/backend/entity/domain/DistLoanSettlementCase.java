package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 满足V2十单里程碑后，由金融部办理的银行贷款结清工单。 */
@Data
@TableName("dist_loan_settlement_case")
public class DistLoanSettlementCase {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long beneficiaryUserId;
    private Long loanOrderId;
    private Long triggerSourceOrderId;
    private Long qualificationOrderId;
    private String ruleVersion;
    private Integer validReferralCount;
    private Integer targetReferralCount;
    private Integer windowMonths;
    private Long carPriceLimitCents;
    /** review_pending/rejected/pending_quote/quoted/payment_confirmed/cancelled/recovery */
    private String settlementStatus;
    private Long bankQuoteCents;
    private LocalDate quoteExpiryDate;
    private Long actualPayoffCents;
    private String paymentProofObjectKey;
    private Long handlerSysUserId;
    private LocalDateTime reachedTime;
    private LocalDateTime submittedTime;
    private Long reviewedBy;
    private LocalDateTime reviewedTime;
    private String rejectReason;
    private LocalDateTime quotedTime;
    private LocalDateTime paidTime;
    private LocalDateTime cancelledTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
