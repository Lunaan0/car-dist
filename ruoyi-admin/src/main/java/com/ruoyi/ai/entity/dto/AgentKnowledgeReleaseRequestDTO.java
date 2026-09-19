package com.ruoyi.ai.entity.dto;

public record AgentKnowledgeReleaseRequestDTO(Integer rolloutPercent, String opinion, Long targetVersionId) {
    public AgentKnowledgeReleaseRequestDTO(Integer rolloutPercent, String opinion) {
        this(rolloutPercent, opinion, null);
    }
}
