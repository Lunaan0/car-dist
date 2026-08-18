package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 月度分红受益人汇总的人工税额修正，正数补扣、负数减扣，金额单位为分。 */
@Data
public class DividendBatchItemTaxAdjustDTO {
    @NotNull(message = "税额修正值不能为空")
    @Min(value = -100000000000L, message = "税额修正值超出允许范围")
    @Max(value = 100000000000L, message = "税额修正值超出允许范围")
    private Long taxAdjustmentCents;

    @NotBlank(message = "税额修正原因不能为空")
    @Size(max = 500, message = "税额修正原因不能超过500个字符")
    private String reason;
}
