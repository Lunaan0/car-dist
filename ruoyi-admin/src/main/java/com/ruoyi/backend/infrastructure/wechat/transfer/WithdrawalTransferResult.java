package com.ruoyi.backend.infrastructure.wechat.transfer;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

/** 微信商家转账结果的归一化表达。 */
@Value
@Builder
public class WithdrawalTransferResult {
    String outBatchNo;
    String outDetailNo;
    String transferBillNo;
    String status;
    String confirmationInfo;
    LocalDateTime expiresAt;
    String failureCode;
    String failureReason;
}
