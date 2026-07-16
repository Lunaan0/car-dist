package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * @author Liuwl
 * @since 2026/6/30
 */
@Data
@Schema(description = "车辆价格试算请求")
public class CalculatePriceDto {

    @Schema(description = "车型 ID", example = "1")
    private Long modelId;

    @Schema(description = "配置版本 ID", example = "10")
    private Long variantId;

    @Schema(description = "销售套餐 ID，不传表示不选择套餐", example = "100")
    private Long packageId;

    @NotNull
    @Min(0)
    @Max(100)
    @Schema(description = "首付比例，单位百分比", example = "20", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer downPaymentRatio;

    @NotNull
    @Min(0)
    @Max(5)
    @Schema(description = "分期年限", example = "3", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer loanYears;
}
