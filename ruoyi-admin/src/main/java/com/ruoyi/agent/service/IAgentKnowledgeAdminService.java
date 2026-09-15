package com.ruoyi.agent.service;

import com.ruoyi.agent.entity.AgentKnowledgeDocument;
import com.ruoyi.agent.entity.AgentKnowledgeRelease;
import com.ruoyi.agent.entity.AgentKnowledgeVersion;
import com.ruoyi.agent.entity.AgentKnowledgeOperationLog;
import com.ruoyi.agent.model.dto.AgentKnowledgeReleaseRequest;
import com.ruoyi.agent.model.dto.AgentKnowledgeReviewRequest;
import com.ruoyi.agent.model.dto.AgentKnowledgeVersionSaveRequest;

import java.util.List;

public interface IAgentKnowledgeAdminService {
    List<AgentKnowledgeDocument> listDocuments();
    AgentKnowledgeDocument getDocument(Long id);
    List<AgentKnowledgeVersion> listVersions(Long documentId);
    AgentKnowledgeVersion getVersion(Long id);
    AgentKnowledgeVersion getPublishedVersion(Long documentId);
    AgentKnowledgeVersion saveDraft(Long documentId, AgentKnowledgeVersionSaveRequest request);
    AgentKnowledgeVersion copyVersion(Long versionId);
    AgentKnowledgeVersion createDraftFromPublished(Long documentId);
    void submit(Long versionId);
    void approve(Long versionId, AgentKnowledgeReviewRequest request);
    void reject(Long versionId, AgentKnowledgeReviewRequest request);
    AgentKnowledgeVersion index(Long versionId);
    AgentKnowledgeRelease release(Long versionId, AgentKnowledgeReleaseRequest request);
    AgentKnowledgeRelease promote(Long releaseId, AgentKnowledgeReleaseRequest request);
    AgentKnowledgeRelease pause(Long releaseId);
    AgentKnowledgeRelease rollback(Long releaseId, AgentKnowledgeReleaseRequest request);
    List<AgentKnowledgeRelease> listReleases(Long documentId);
    AgentKnowledgeVersion updateDraft(Long versionId, AgentKnowledgeVersionSaveRequest request);
    List<AgentKnowledgeOperationLog> listOperationLogs(Long documentId, Long versionId);
}
