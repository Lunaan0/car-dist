package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 后台编辑技师资料时调整单项已审核技能的接单状态。 */
@Data
public class ServiceTechnicianSkillStatusDTO {

    @NotNull(message = "技师ID不能为空")
    private Long technicianId;

    @NotNull(message = "技能ID不能为空")
    private Long skillId;

    /** AVAILABLE：允许该技能匹配新订单；RESTING：仅暂停该技能。 */
    @NotBlank(message = "技能接单状态不能为空")
    private String serviceStatus;
}
