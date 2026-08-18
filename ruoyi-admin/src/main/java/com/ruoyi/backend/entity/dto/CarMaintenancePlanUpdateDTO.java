package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 单车目标里程与计划状态调整参数。 */
@Data
public class CarMaintenancePlanUpdateDTO {
    @Min(value = 1, message = "目标里程必须大于0")
    @Max(value = 3000000, message = "目标里程不能大于3000000公里")
    private Integer targetMileageKm;
    @Pattern(regexp = "active|suspended|completed", message = "计划状态不合法")
    private String planStatus;
    @NotBlank(message = "调整原因不能为空")
    @Size(max = 500, message = "调整原因不能超过500个字符")
    private String reason;
    @NotNull(message = "并发版本不能为空")
    private Integer version;
}
