package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AgentReminderCreateDTO {
    @NotBlank(message = "督办类型不能为空")
    private String reminderType;
    @NotBlank(message = "督办内容不能为空")
    @Size(max = 500, message = "督办内容不能超过500字")
    private String reminderContent;
}
