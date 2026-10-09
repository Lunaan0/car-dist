package com.ruoyi.server.entity.dto;

import lombok.Data;

/** App 只可选择通道，金额和台账范围始终由服务端按当前钱包计算。 */
@Data
public class AppWithdrawalChannelDTO {
    private String payoutChannel;
    private Long payoutAccountId;
    /** 全额申请的重试身份，金额仍由服务端计算。 */
    private String clientRequestId;
}
