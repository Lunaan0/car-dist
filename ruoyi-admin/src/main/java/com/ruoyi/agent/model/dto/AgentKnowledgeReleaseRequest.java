package com.ruoyi.agent.model.dto;

public record AgentKnowledgeReleaseRequest(Integer rolloutPercent, String opinion, Long targetVersionId) {
    public AgentKnowledgeReleaseRequest(Integer rolloutPercent, String opinion) {
        this(rolloutPercent, opinion, null);
    }
}
