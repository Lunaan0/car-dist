package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import jakarta.validation.constraints.Pattern;

import java.util.List;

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
    @Schema(description = "首付比例，单位百分比；贷款年限大于0时允许传0表示零首付，0与0年组合表示全款",
        example = "20", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer downPaymentRatio;

    @NotNull
    @Min(0)
    @Max(7)
    @Schema(description = "分期年限；大于0表示贷款，0仅与0首付组合表示全款",
        example = "3", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer loanYears;

    /**
     * App 试算时选中的保险方案。非空时，保险预估金额按方案中必选保障项和用户勾选的可选保障项计算。
     */
    private Long insuranceProductId;

    /**
     * 用户勾选的方案内可选保障项。服务端始终会补齐方案配置的必选保障项，客户端不能以此移除必选项。
     */
    private List<Long> insuranceCoverageItemIds;

    @Pattern(regexp = "million_100|million_200|million_300|million_500", message = "三者险保额选项不合法")
    private String thirdPartyCoverage;

    @Pattern(regexp = "per_seat_10_thousand|per_seat_50_thousand|per_seat_100_thousand|per_seat_200_thousand",
            message = "座位险保额选项不合法")
    private String seatCoverage;

    /** 车损险等附加险编码，具体可选项由报价服务校验。 */
    private List<String> additionalCoverages;
}
