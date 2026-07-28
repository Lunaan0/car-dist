package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/** 后台发起购车款退款的入参。 */
@Data
public class CarPaymentRefundDTO {

    @NotNull(message = "退款金额不能为空")
    @Positive(message = "退款金额必须大于0")
    private Long amountCents;

    @NotBlank(message = "退款原因不能为空")
    private String reason;
}
