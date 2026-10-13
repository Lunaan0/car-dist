package com.ruoyi.ai.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AgentSystemPromptSaveRequestDTO(
    @NotBlank(message = "系统提示词不能为空")
    @Size(max = 200_000, message = "系统提示词不能超过 200000 个字符")
    String content
) {
}
