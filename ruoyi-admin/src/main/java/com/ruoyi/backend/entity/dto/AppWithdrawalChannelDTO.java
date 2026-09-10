package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** App 只可选择通道，金额和台账范围始终由服务端按当前钱包计算。 */
@Data
public class AppWithdrawalChannelDTO {
    private String payoutChannel;
}
