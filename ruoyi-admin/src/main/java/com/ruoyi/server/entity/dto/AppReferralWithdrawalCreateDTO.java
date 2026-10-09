package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AppReferralWithdrawalCreateDTO {
    @NotNull(message = "提现金额不能为空")
    @Min(value = 1, message = "提现金额必须大于0")
    private Long amountCents;
    /** 银行卡提现必填；微信零钱提现由服务端校验微信身份快照。 */
    private Long bankCardId;
    /** bank_transfer / wechat_transfer；缺省兼容银行卡。 */
    private String payoutChannel;
    private Long payoutAccountId;
    @NotBlank(message = "提现幂等键不能为空")
    @Size(max = 80, message = "提现幂等键过长")
    private String idempotencyKey;
}
