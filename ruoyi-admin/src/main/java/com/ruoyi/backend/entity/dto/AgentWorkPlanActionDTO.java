package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AgentWorkPlanActionDTO {
    private Integer version;
    @Size(max = 500, message = "意见不能超过500字")
    private String opinion;
    @NotBlank(message = "请填写原因")
    @Size(max = 500, message = "原因不能超过500字")
    private String reason;
}
