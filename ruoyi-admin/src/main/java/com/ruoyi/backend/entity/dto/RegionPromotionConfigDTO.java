package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/** 后台可调整的区域公司资格门槛。三个级别必须保持严格递增。 */
@Data
public class RegionPromotionConfigDTO {
    @NotNull @Positive @Max(100000)
    private Integer districtThreshold;
    @NotNull @Positive @Max(100000)
    private Integer cityThreshold;
    @NotNull @Positive @Max(100000)
    private Integer provinceThreshold;
}
