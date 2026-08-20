package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AgentWorkPlanVersionDTO {
    @NotNull(message = "版本号不能为空")
    private Integer version;
}
