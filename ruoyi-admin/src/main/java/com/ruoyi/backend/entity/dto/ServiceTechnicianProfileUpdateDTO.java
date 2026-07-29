package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台维护技师基础服务资料；不包含审核、技能与接单状态字段。 */
@Data
public class ServiceTechnicianProfileUpdateDTO {

    @NotNull(message = "技师ID不能为空")
    private Long technicianId;

    @NotBlank(message = "服务区域不能为空")
    @Size(max = 255, message = "服务区域不能超过255个字符")
    private String serviceArea;

    @NotNull(message = "从业年限不能为空")
    @Min(value = 0, message = "从业年限不能小于0")
    @Max(value = 80, message = "从业年限不能大于80")
    private Integer workYears;
}
