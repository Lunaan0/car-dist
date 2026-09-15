package com.ruoyi.backend.infrastructure.wechat.transfer;

import lombok.Builder;
import lombok.Value;

/** 服务端向微信商家转账 Provider 传递的不可变提现事实，不包含任何小程序 API 参数。 */
@Value
@Builder
public class WithdrawalTransferRequest {
    Long withdrawalId;
    String withdrawalNo;
    String requestId;
    String appId;
    String openid;
    Long amountCents;
    String userName;
}
