package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 车型厂家保养规则保存参数。 */
@Data
public class CarMaintenanceRuleSaveDTO {
    private Long id;
    @NotNull(message = "车型版本不能为空")
    private Long variantId;
    @NotNull(message = "首保目标里程不能为空")
    @Min(value = 1, message = "首保目标里程必须大于0")
    @Max(value = 3000000, message = "首保目标里程不能大于3000000公里")
    private Integer firstMaintenanceMileageKm;
    @NotNull(message = "后续保养间隔不能为空")
    @Min(value = 1, message = "后续保养间隔必须大于0")
    @Max(value = 3000000, message = "后续保养间隔不能大于3000000公里")
    private Integer regularIntervalKm;
    private Boolean enabled = true;
    @Size(max = 500, message = "规则说明不能超过500个字符")
    private String remark;
}
