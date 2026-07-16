package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 后台手工暂停或恢复已审核技师的接单资格。 */
@Data
public class ServiceTechnicianStatusDTO {
    @NotNull(message = "技师 ID 不能为空")
    private Long technicianId;

    /** AVAILABLE：允许新派单；RESTING：暂停新派单。 */
    @NotBlank(message = "接单状态不能为空")
    private String serviceStatus;
}
