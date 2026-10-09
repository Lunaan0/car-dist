package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

/** 财务提现审核视图，明确排除银行卡密文和绑定记录内部主键。 */
@Data
public class FinanceWithdrawalVO {

    private Long id;
    private String withdrawalNo;
    private Long applicantUserId;
    private String applicantName;
    private String bankName;
    private String cardHolder;
    private Long applyAmountCents;
    private String payoutChannel;
    private String payoutStatus;
    private String payoutEnvironment;
    private boolean onlinePayout;
    private boolean payoutBusinessSettled;
    private boolean canCancelOnlinePayout;
    private LocalDateTime payoutExpiresAt;
    private String wechatOutBatchNo;
    private String wechatOutDetailNo;
    private String wechatTransferBillNo;
    private String wechatFailureCode;
    private String wechatFailureReason;
    private LocalDateTime wechatLastQueryTime;
    private LocalDateTime wechatCallbackTime;
    private String auditStatus;
    private String auditBy;
    private LocalDateTime auditTime;
    private String auditRemark;
    private String paidBy;
    private LocalDateTime paidTime;
    private String paymentVoucherNo;
    private String paymentChannel;
    private String remark;
    private Date createTime;
}
