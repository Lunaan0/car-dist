package com.ruoyi.server.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AppReferralWithdrawalVO {
    private Long id;
    private String withdrawalNo;
    private Long amountCents;
    private String status;
    private String statusText;
    private String payoutChannel;
    private String payoutStatus;
    private String payoutEnvironment;
    private boolean payoutBusinessSettled;
    private String nextAction;
    private LocalDateTime payoutExpiresAt;
    private String bankName;
    private String cardHolder;
    private LocalDateTime createTime;
    private LocalDateTime paidTime;
    private String auditRemark;
}
