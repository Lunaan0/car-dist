package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 维保预约改期确认或拒绝参数。 */
@Data
public class MaintenanceAppointmentChangeDecisionDTO {
    @NotBlank(message = "处理结果不能为空")
    private String decision;

    @Size(max = 500, message = "处理原因不能超过 500 个字符")
    private String reason;
}
