package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/** App 提现出款动作投影；不返回 openid、银行卡密文或微信原始确认包。 */
@Data
@Builder
public class AppWithdrawalPayoutActionVO {
    private Long withdrawalId;
    private String withdrawalNo;
    private String payoutChannel;
    private String payoutStatus;
    private String nextAction;
    private LocalDateTime payoutExpiresAt;
    private String wechatTransferBillNo;
    private String failureReason;
    /** 仅当已核验原生 App 确认入口且当前用户本人访问时才有值。 */
    private String confirmationInfo;
}
