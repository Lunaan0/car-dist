package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class IncomeAllocationAdjustDTO {
    @NotNull(message = "调整后金额不能为空")
    @Min(value = 0, message = "调整后金额不能小于0")
    @Max(value = 100000000000L, message = "调整后金额超出允许范围")
    private Long adjustedAmountCents;
    @NotBlank(message = "调整原因不能为空")
    @Size(max = 500, message = "调整原因不能超过500个字符")
    private String reason;
}
