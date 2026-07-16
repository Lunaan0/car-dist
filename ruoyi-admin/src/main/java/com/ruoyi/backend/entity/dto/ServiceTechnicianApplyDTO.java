package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/** 技师在 App 中提交或补正自己的执业申请。 */
@Data
public class ServiceTechnicianApplyDTO {
    @Min(value = 0, message = "从业年限不能小于 0")
    @Max(value = 80, message = "从业年限不能大于 80")
    private Integer workYears;
    @NotEmpty(message = "请至少选择一种可承接服务")
    private List<String> serviceTypes;
    @NotBlank(message = "服务区域不能为空")
    private String serviceArea;
    @NotBlank(message = "技能说明不能为空")
    private String skillSummary;
    private String certificateUrls;
}
