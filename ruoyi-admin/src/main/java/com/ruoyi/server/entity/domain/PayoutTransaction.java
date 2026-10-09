package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** 一个提现申请一个不可变出款请求；渠道事实与业务核销分别持久化。 */
@Getter
@Setter
@TableName("payout_transaction")
public class PayoutTransaction {
    @TableId(type = IdType.AUTO) private Long id;
    private Long withdrawalId;
    private Long applicantUserId;
    private String requestNo;
    private String provider;
    private String channelProfileId;
    private String paymentEnvironment;
    private String merchantIdSnapshot;
    private String appIdSnapshot;
    private Long amountCents;
    private Long accountIdSnapshot;
    private Long accountRevisionSnapshot;
    @JsonIgnore private String recipientAccountCiphertext;
    @JsonIgnore private String recipientNameCiphertext;
    private String status;
    private String authorizedBy;
    private LocalDateTime authorizedAt;
    private LocalDateTime firstAttemptAt;
    private String channelTransferNo;
    @JsonIgnore private String confirmationCiphertext;
    private LocalDateTime expiresAt;
    private Boolean cancelRequested;
    private String channelLeaseToken;
    private LocalDateTime channelLeaseUntil;
    private String channelLastError;
    private LocalDateTime lastQueryTime;
    private Boolean businessSettled;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
