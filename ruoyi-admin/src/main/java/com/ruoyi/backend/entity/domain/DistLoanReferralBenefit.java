package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 车主V2推荐权益、月供代还工单及退款追偿记录。 */
@Data
@TableName("dist_loan_referral_benefit")
public class DistLoanReferralBenefit {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long beneficiaryUserId;
    private Long loanOrderId;
    private Long sourceReferralOrderId;
    private Long referralRecordId;
    private Long qualificationOrderId;
    private String rewardMode;
    private String ruleVersion;
    private String benefitType;
    private Long repaymentRecordId;
    private Long amountCents;
    private String benefitStatus;
    private String idempotencyKey;
    private Integer milestoneCounted;
    private Long reversalSourceOrderId;
    private String paymentProofObjectKey;
    private Long remainingPrincipalCentsAfter;
    private Long handlerSysUserId;
    private LocalDateTime depositPaidTime;
    private LocalDateTime appliedTime;
    private LocalDateTime submittedTime;
    private Long reviewedBy;
    private LocalDateTime reviewedTime;
    private String rejectReason;
    private LocalDateTime fulfilledTime;
    private LocalDateTime reversedTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
