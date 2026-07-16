package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 单个保险保障项目在某保险产品中的报价配置。 */
@Data
public class InsuranceProductCoverageSaveDTO {

    @NotNull(message = "保障项目不能为空")
    private Long coverageItemId;

    @NotNull(message = "项目保费不能为空")
    @Min(value = 0, message = "项目保费不能小于0")
    private Long premiumCents;

    /** true 表示切换到基本险套餐时自动勾选。 */
    private Boolean basicDefault;
}
