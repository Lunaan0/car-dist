package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 门店提交区域公司资格申请时的行政区域参数。 */
@Data
public class RegionPromotionApplicationSaveDTO {
    @NotBlank
    private String targetLevel;
    private String provinceName;
    private String cityName;
    private String districtName;
}
