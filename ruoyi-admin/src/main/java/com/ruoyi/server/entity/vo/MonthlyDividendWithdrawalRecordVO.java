package com.ruoyi.server.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/** 区域分红钱包专用的提现记录，严格不混入个人推广或门店收益提现。 */
@Data
@Builder
public class MonthlyDividendWithdrawalRecordVO {
    private Long id;
    private String withdrawalNo;
    private Long applyAmountCents;
    private String auditStatus;
    private String statusText;
    private String payoutChannel;
    private String payoutStatus;
    private String payoutEnvironment;
    private boolean payoutBusinessSettled;
    private String nextAction;
    private LocalDateTime payoutExpiresAt;
    private String bankName;
    private String paymentChannel;
    private String auditRemark;
    private LocalDateTime createTime;
    private LocalDateTime paidTime;
}
