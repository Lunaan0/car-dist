package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 调度员对维保或救援订单手工派单。 */
@Data
public class ServiceTechnicianAssignDTO {
    @NotNull(message = "技师 ID 不能为空")
    private Long technicianId;
}
