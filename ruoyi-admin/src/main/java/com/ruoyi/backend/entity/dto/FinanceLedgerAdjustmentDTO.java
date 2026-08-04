package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台调账不改写原台账，而是追加一条可审计的正/负调整流水。 */
@Data
public class FinanceLedgerAdjustmentDTO {
    @NotNull(message = "目标台账不能为空")
    private Long targetLedgerId;

    @NotBlank(message = "调整方向不能为空")
    @Pattern(regexp = "increase|decrease", message = "调整方向仅支持increase或decrease")
    private String direction;

    @NotNull(message = "调整金额不能为空")
    @Positive(message = "调整金额必须为正数，减少金额请使用decrease方向")
    @Max(value = 1000000000L, message = "单次调整不能超过1000万元")
    private Long amountCents;

    @NotBlank(message = "调账幂等键不能为空")
    @Size(max = 120, message = "调账幂等键不能超过120个字符")
    private String idempotencyKey;

    @NotBlank(message = "调账原因不能为空")
    @Size(max = 500, message = "调账原因不能超过500个字符")
    private String reason;
}
