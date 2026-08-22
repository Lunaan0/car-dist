package com.ruoyi.backend.entity.dto;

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
    @NotNull(message = "收款银行卡不能为空")
    private Long bankCardId;
    @NotBlank(message = "提现幂等键不能为空")
    @Size(max = 80, message = "提现幂等键过长")
    private String idempotencyKey;
}
