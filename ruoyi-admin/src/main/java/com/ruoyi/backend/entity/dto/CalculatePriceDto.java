package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * @author Liuwl
 * @since 2026/6/30
 */
@Data
public class CalculatePriceDto {
    private Long modelId;
    private Long variantId;

    /** 首付比例（%），如 20、30、40 */
    @NotNull
    @Min(0)
    @Max(100)
    private Integer downPaymentRatio;

    /** 分期年限（年），如 1/2/3/4/5 */
    @NotNull
    @Min(1)
    @Max(5)
    private Integer loanYears;
}
