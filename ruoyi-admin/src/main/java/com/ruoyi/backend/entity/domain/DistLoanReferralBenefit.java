package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 首次推荐月供减免、满十台已还月供返还及退款债务追偿。 */
@Data
@TableName("dist_loan_referral_benefit")
public class DistLoanReferralBenefit {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long beneficiaryUserId;
    private Long loanOrderId;
    private Long sourceReferralOrderId;
    private String benefitType;
    private Long repaymentRecordId;
    private Long amountCents;
    private String benefitStatus;
    private String idempotencyKey;
    private Long reversalSourceOrderId;
    private LocalDateTime appliedTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
