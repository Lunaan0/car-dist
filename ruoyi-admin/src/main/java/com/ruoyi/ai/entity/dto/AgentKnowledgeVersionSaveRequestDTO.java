package com.ruoyi.ai.entity.dto;

/** 保存知识库草稿的请求。 */
public record AgentKnowledgeVersionSaveRequestDTO(Long versionId, String documentName, String description, String content) {
    public AgentKnowledgeVersionSaveRequestDTO(String documentName, String description, String content) {
        this(null, documentName, description, content);
    }
}
