package com.ruoyi.ai.entity.dto;

import jakarta.validation.constraints.Size;

public record AgentSystemPromptReviewRequestDTO(
    @Size(max = 2000, message = "审核意见不能超过 2000 个字符")
    String opinion
) {
}
