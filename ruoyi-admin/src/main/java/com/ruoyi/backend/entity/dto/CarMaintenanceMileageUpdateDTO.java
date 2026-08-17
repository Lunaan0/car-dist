package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台人工登记或纠正车辆当前里程。 */
@Data
public class CarMaintenanceMileageUpdateDTO {
    @NotNull(message = "当前里程不能为空")
    @Min(value = 0, message = "当前里程不能小于0")
    @Max(value = 3000000, message = "当前里程不能大于3000000公里")
    private Integer currentMileageKm;
    private Boolean correction = false;
    @Size(max = 500, message = "变更原因不能超过500个字符")
    private String reason;
    @NotNull(message = "并发版本不能为空")
    private Integer version;
}
