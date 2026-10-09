package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 区域代理按金额申请月度分红提现；金额统一以分传输，避免浮点金额误差。 */
@Data
public class AppMonthlyDividendWithdrawalCreateDTO {

    @NotNull(message = "提现金额不能为空")
    @Min(value = 1, message = "提现金额必须大于0")
    private Long amountCents;

    /**
     * 当前页面展示的银行卡 ID。服务端会二次比对，防止用户在提交前换卡而误用旧页面的数据。
     */
    private Long bankCardId;
    private String payoutChannel;
    private Long payoutAccountId;

    @NotBlank(message = "提现幂等键不能为空")
    @Size(max = 80, message = "提现幂等键过长")
    private String idempotencyKey;
}
