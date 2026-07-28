package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.Valid;
import lombok.Data;

import java.util.List;

/** 技师在 App 中提交或补正自己的执业申请。 */
@Data
public class ServiceTechnicianApplyDTO {
    @Min(value = 0, message = "从业年限不能小于 0")
    @Max(value = 80, message = "从业年限不能大于 80")
    private Integer workYears;
    /** 可多选；再次提交时只会新增尚未登记的技能，已审核通过技能保持有效。 */
    @Valid
    private List<ServiceTechnicianSkillApplyDTO> skills;
    @NotBlank(message = "服务区域不能为空")
    private String serviceArea;
    private String skillSummary;
}
