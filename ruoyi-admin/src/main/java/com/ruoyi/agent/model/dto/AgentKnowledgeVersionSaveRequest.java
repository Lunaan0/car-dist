package com.ruoyi.agent.model.dto;

/** 保存知识库草稿的请求。 */
public record AgentKnowledgeVersionSaveRequest(Long versionId, String documentName, String description, String content) {
    public AgentKnowledgeVersionSaveRequest(String documentName, String description, String content) {
        this(null, documentName, description, content);
    }
}
