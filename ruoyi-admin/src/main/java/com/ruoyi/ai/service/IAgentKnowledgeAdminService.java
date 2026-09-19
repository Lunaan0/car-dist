package com.ruoyi.ai.service;

import com.ruoyi.ai.entity.po.AgentKnowledgeDocument;
import com.ruoyi.ai.entity.po.AgentKnowledgeRelease;
import com.ruoyi.ai.entity.po.AgentKnowledgeVersion;
import com.ruoyi.ai.entity.po.AgentKnowledgeOperationLog;
import com.ruoyi.ai.entity.dto.AgentKnowledgeReleaseRequestDTO;
import com.ruoyi.ai.entity.dto.AgentKnowledgeReviewRequestDTO;
import com.ruoyi.ai.entity.dto.AgentKnowledgeVersionSaveRequestDTO;

import java.util.List;

public interface IAgentKnowledgeAdminService {
    List<AgentKnowledgeDocument> listDocuments();
    AgentKnowledgeDocument getDocument(Long id);
    List<AgentKnowledgeVersion> listVersions(Long documentId);
    AgentKnowledgeVersion getVersion(Long id);
    AgentKnowledgeVersion getPublishedVersion(Long documentId);
    AgentKnowledgeVersion saveDraft(Long documentId, AgentKnowledgeVersionSaveRequestDTO request);
    AgentKnowledgeVersion copyVersion(Long versionId);
    AgentKnowledgeVersion createDraftFromPublished(Long documentId);
    void submit(Long versionId);
    void approve(Long versionId, AgentKnowledgeReviewRequestDTO request);
    void reject(Long versionId, AgentKnowledgeReviewRequestDTO request);
    AgentKnowledgeVersion index(Long versionId);
    AgentKnowledgeRelease release(Long versionId, AgentKnowledgeReleaseRequestDTO request);
    AgentKnowledgeRelease promote(Long releaseId, AgentKnowledgeReleaseRequestDTO request);
    AgentKnowledgeRelease pause(Long releaseId);
    AgentKnowledgeRelease rollback(Long releaseId, AgentKnowledgeReleaseRequestDTO request);
    List<AgentKnowledgeRelease> listReleases(Long documentId);
    AgentKnowledgeVersion updateDraft(Long versionId, AgentKnowledgeVersionSaveRequestDTO request);
    List<AgentKnowledgeOperationLog> listOperationLogs(Long documentId, Long versionId);
}
