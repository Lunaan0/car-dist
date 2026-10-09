package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** 仅存模拟渠道事实，不直接改变提现台账；请求及收款身份加密保存。 */
@Getter
@Setter
@TableName("mock_payout_fact")
public class MockPayoutFact {
    @TableId(type = IdType.AUTO) private Long id;
    private String channelProfileId;
    private String requestNo;
    private String provider;
    private String merchantIdSnapshot;
    private String appIdSnapshot;
    private Long amountCents;
    @JsonIgnore private String requestCiphertext;
    private String status;
    private String channelTransferNo;
    private String errorCode;
    private String updatedBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
