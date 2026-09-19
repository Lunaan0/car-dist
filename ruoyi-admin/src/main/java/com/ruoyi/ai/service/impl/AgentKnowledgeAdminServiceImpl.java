package com.ruoyi.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.ai.model.entity.AgentKnowledgeDocument;
import com.ruoyi.ai.model.entity.AgentKnowledgeOperationLog;
import com.ruoyi.ai.model.entity.AgentKnowledgeRelease;
import com.ruoyi.ai.model.entity.AgentKnowledgeVersion;
import com.ruoyi.ai.mapper.AgentKnowledgeDocumentMapper;
import com.ruoyi.ai.mapper.AgentKnowledgeOperationLogMapper;
import com.ruoyi.ai.mapper.AgentKnowledgeReleaseMapper;
import com.ruoyi.ai.mapper.AgentKnowledgeVersionMapper;
import com.ruoyi.ai.model.dto.AgentKnowledgeReleaseRequestDTO;
import com.ruoyi.ai.model.dto.AgentKnowledgeReviewRequestDTO;
import com.ruoyi.ai.model.dto.AgentKnowledgeVersionSaveRequestDTO;
import com.ruoyi.ai.service.IAgentKnowledgeAdminService;
import com.ruoyi.ai.service.IAgentKnowledgeService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/** 知识库后台版本、审核、索引与发布服务。 */
@Service
@RequiredArgsConstructor
public class AgentKnowledgeAdminServiceImpl implements IAgentKnowledgeAdminService {
    private static final String DOCUMENT_KEY = "customer-service-business-knowledge";
    private static final String DRAFT = "draft";
    private static final String REVIEWING = "reviewing";
    private static final String APPROVED = "approved";
    private static final String INDEXED = "indexed";
    private static final String CANARY = "canary";
    private static final String PUBLISHED = "published";
    private static final String ROLLED_BACK = "rolled_back";
    private static final String PAUSED = "paused";

    private final AgentKnowledgeDocumentMapper documentMapper;
    private final AgentKnowledgeVersionMapper versionMapper;
    private final AgentKnowledgeReleaseMapper releaseMapper;
    private final AgentKnowledgeOperationLogMapper operationLogMapper;
    private final IAgentKnowledgeService knowledgeService;

    @Override public List<AgentKnowledgeDocument> listDocuments() { return documentMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeDocument>().eq(AgentKnowledgeDocument::getDocumentKey, DOCUMENT_KEY).orderByAsc(AgentKnowledgeDocument::getId)); }
    @Override public AgentKnowledgeDocument getDocument(Long id) { AgentKnowledgeDocument d = documentMapper.selectById(id); if (d == null) throw new ServiceException("知识库文档不存在"); return d; }
    @Override public List<AgentKnowledgeVersion> listVersions(Long documentId) { getDocument(documentId); return versionMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeVersion>().eq(AgentKnowledgeVersion::getDocumentId, documentId).orderByDesc(AgentKnowledgeVersion::getVersionNo)); }
    @Override public AgentKnowledgeVersion getVersion(Long id) { AgentKnowledgeVersion v = versionMapper.selectById(id); if (v == null) throw new ServiceException("知识库版本不存在"); getDocument(v.getDocumentId()); return v; }
    @Override public AgentKnowledgeVersion getPublishedVersion(Long documentId) {
        AgentKnowledgeDocument document = documentId == null
            ? listDocuments().stream().findFirst().orElseThrow(() -> new ServiceException("知识库文档不存在"))
            : getDocument(documentId);
        if (document.getPublishedVersionId() == null) throw new ServiceException("当前知识库尚未启用可检索版本");
        return getVersion(document.getPublishedVersionId());
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeVersion saveDraft(Long documentId, AgentKnowledgeVersionSaveRequestDTO request) {
        return createDraft(documentId, request, null, "create_draft", null);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeVersion updateDraft(Long versionId, AgentKnowledgeVersionSaveRequestDTO request) {
        AgentKnowledgeVersion v = getVersion(versionId); require(v, DRAFT); validateContent(request == null ? null : request.content()); String before = summary(v);
        applyContent(v, request.content()); v.setUpdateBy(operatorName()); versionMapper.updateById(v); AgentKnowledgeDocument d = getDocument(v.getDocumentId()); updateDocumentMetadata(d, request); documentMapper.updateById(d); audit("edit_draft", d.getId(), versionId, null, "success", before, summary(v)); return v;
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeVersion copyVersion(Long versionId) { AgentKnowledgeVersion source = getVersion(versionId); return createDraft(source.getDocumentId(), new AgentKnowledgeVersionSaveRequestDTO(null, null, null, source.getContent()), source.getId(), "copy_version", summary(source)); }

    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeVersion createDraftFromPublished(Long documentId) {
        AgentKnowledgeVersion source = getPublishedVersion(documentId);
        return createDraft(documentId, new AgentKnowledgeVersionSaveRequestDTO(null, null, null, source.getContent()), source.getId(), "edit_published_as_draft", summary(source));
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void submit(Long id) { AgentKnowledgeVersion v = getVersion(id); require(v, DRAFT); v.setStatus(REVIEWING); v.setSubmittedBy(operatorId()); v.setSubmittedAt(LocalDateTime.now()); v.setUpdateBy(operatorName()); versionMapper.updateById(v); audit("submit", v.getDocumentId(), id, null, "success", DRAFT, REVIEWING); }
    @Override @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, AgentKnowledgeReviewRequestDTO r) { AgentKnowledgeVersion v = getVersion(id); require(v, REVIEWING); v.setStatus(APPROVED); v.setReviewedBy(operatorId()); v.setReviewOpinion(r == null ? null : r.opinion()); v.setReviewedAt(LocalDateTime.now()); v.setUpdateBy(operatorName()); versionMapper.updateById(v); audit("approve", v.getDocumentId(), id, null, "success", REVIEWING, APPROVED); }
    @Override @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, AgentKnowledgeReviewRequestDTO r) { AgentKnowledgeVersion v = getVersion(id); require(v, REVIEWING); v.setStatus(DRAFT); v.setReviewedBy(operatorId()); v.setReviewOpinion(r == null ? null : r.opinion()); v.setReviewedAt(LocalDateTime.now()); v.setUpdateBy(operatorName()); versionMapper.updateById(v); audit("reject", v.getDocumentId(), id, null, "success", REVIEWING, DRAFT); }

    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeVersion index(Long id) {
        AgentKnowledgeVersion v = getVersion(id); if (!APPROVED.equals(v.getStatus()) && !"failed".equals(v.getStatus())) throw new ServiceException("当前版本状态不允许构建索引");
        try { v.setStatus("indexing"); v.setIndexStatus("indexing"); versionMapper.updateById(v); knowledgeService.indexVersion(v); audit("index", v.getDocumentId(), id, null, "success", "indexing", INDEXED); return getVersion(id); }
        catch (RuntimeException ex) { v.setStatus("failed"); v.setIndexStatus("failed"); v.setErrorMessage(ex.getMessage()); versionMapper.updateById(v); audit("index", v.getDocumentId(), id, null, "failed", "indexing", ex.getMessage()); throw ex; }
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeRelease release(Long id, AgentKnowledgeReleaseRequestDTO r) {
        AgentKnowledgeVersion v = getVersion(id);
        if (!INDEXED.equals(v.getStatus())) throw new ServiceException("知识库版本必须先完成索引");
        int p = validatePercent(r == null ? null : r.rolloutPercent());
        AgentKnowledgeDocument d = getDocument(v.getDocumentId());
        rejectDuplicateCanary(d, v);
        // Redis manifest 丢失时先恢复该历史版本向量；完整清单命中时不会重复调用 embedding。
        knowledgeService.indexVersion(v);
        AgentKnowledgeRelease rel = new AgentKnowledgeRelease(); rel.setDocumentId(d.getId()); rel.setVersionId(v.getId()); rel.setPreviousVersionId(d.getPublishedVersionId()); rel.setRolloutPercent(p); rel.setStatus(p >= 100 ? PUBLISHED : CANARY); rel.setReleasedBy(operatorId()); rel.setReleasedAt(LocalDateTime.now()); rel.setStartsAt(LocalDateTime.now()); rel.setReleaseOpinion(r == null ? null : r.opinion()); releaseMapper.insert(rel); applyReleaseState(d, v, rel, p); audit("release", d.getId(), id, rel.getId(), "success", null, rel.getStatus() + ":" + p); return rel;
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeRelease promote(Long releaseId, AgentKnowledgeReleaseRequestDTO r) { AgentKnowledgeRelease rel = getRelease(releaseId); if (!CANARY.equals(rel.getStatus())) throw new ServiceException("只有灰度中的发布记录可以扩大灰度"); int p = validatePercent(r == null ? null : r.rolloutPercent()); if (p <= rel.getRolloutPercent()) throw new ServiceException("灰度比例只能逐步扩大"); AgentKnowledgeDocument d = getDocument(rel.getDocumentId()); AgentKnowledgeVersion v = getVersion(rel.getVersionId()); requireIndexed(v); knowledgeService.indexVersion(v); rel.setRolloutPercent(p); rel.setStatus(p >= 100 ? PUBLISHED : CANARY); rel.setReleaseOpinion(r == null ? null : r.opinion()); releaseMapper.updateById(rel); applyReleaseState(d, v, rel, p); audit("promote", d.getId(), v.getId(), releaseId, "success", String.valueOf(p), rel.getStatus()); return rel; }
    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeRelease pause(Long releaseId) { AgentKnowledgeRelease rel = getRelease(releaseId); if (PAUSED.equals(rel.getStatus())) return rel; if (!CANARY.equals(rel.getStatus())) throw new ServiceException("只有灰度中的发布记录可以暂停"); rel.setStatus(PAUSED); rel.setEndsAt(LocalDateTime.now()); releaseMapper.updateById(rel); AgentKnowledgeDocument d = getDocument(rel.getDocumentId()); d.setCandidateVersionId(null); d.setRolloutPercent(0); if (d.getPublishedVersionId() != null) { d.setStatus(PUBLISHED); knowledgeService.activateVersion(d, getVersion(d.getPublishedVersionId()), 0); } else { d.setStatus(DRAFT); knowledgeService.deactivateVersion(d); } documentMapper.updateById(d); audit("pause", d.getId(), rel.getVersionId(), releaseId, "success", CANARY, PAUSED); return rel; }
    @Override @Transactional(rollbackFor = Exception.class)
    public AgentKnowledgeRelease rollback(Long releaseId, AgentKnowledgeReleaseRequestDTO r) {
        AgentKnowledgeRelease rel = getRelease(releaseId);
        if (ROLLED_BACK.equals(rel.getStatus())) return rel;
        if (!CANARY.equals(rel.getStatus()) && !PUBLISHED.equals(rel.getStatus())) throw new ServiceException("当前发布记录不允许回滚");
        AgentKnowledgeDocument d = getDocument(rel.getDocumentId());
        Long targetId = r == null ? null : r.targetVersionId();
        if (targetId == null) targetId = rel.getPreviousVersionId() != null ? rel.getPreviousVersionId() : d.getPublishedVersionId();
        if (targetId == null) throw new ServiceException("没有可回滚的生产版本");
        AgentKnowledgeVersion target = getVersion(targetId);
        if (!Objects.equals(target.getDocumentId(), d.getId())) throw new ServiceException("回滚目标版本不属于当前知识库");
        if (!INDEXED.equals(target.getStatus()) && !PUBLISHED.equals(target.getStatus()) && !CANARY.equals(target.getStatus())) throw new ServiceException("回滚目标版本尚未完成索引");
        requireIndexed(target);
        // 已有 v2 manifest 时只校验并返回；清单缺失时先完成向量恢复，失败不会切换线上指针。
        knowledgeService.indexVersion(target);
        d.setPublishedVersionId(target.getId()); d.setCandidateVersionId(null); d.setRolloutPercent(0); d.setStatus(PUBLISHED); documentMapper.updateById(d);
        knowledgeService.activateVersion(d, target, 0);
        target.setStatus(PUBLISHED); target.setPublishedAt(LocalDateTime.now()); versionMapper.updateById(target);
        rel.setStatus(ROLLED_BACK); rel.setRollbackVersionId(target.getId()); rel.setEndsAt(LocalDateTime.now()); rel.setReleaseOpinion(r == null ? null : r.opinion()); releaseMapper.updateById(rel);
        audit("rollback", d.getId(), target.getId(), releaseId, "success", String.valueOf(rel.getVersionId()), String.valueOf(target.getId()));
        return rel;
    }

    @Override public List<AgentKnowledgeOperationLog> listOperationLogs(Long documentId, Long versionId) { LambdaQueryWrapper<AgentKnowledgeOperationLog> w = new LambdaQueryWrapper<>(); if (documentId != null) w.eq(AgentKnowledgeOperationLog::getDocumentId, documentId); if (versionId != null) w.eq(AgentKnowledgeOperationLog::getVersionId, versionId); return operationLogMapper.selectList(w.orderByDesc(AgentKnowledgeOperationLog::getCreateTime).orderByDesc(AgentKnowledgeOperationLog::getId)); }
    @Override public List<AgentKnowledgeRelease> listReleases(Long documentId) { getDocument(documentId); return releaseMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeRelease>().eq(AgentKnowledgeRelease::getDocumentId, documentId).orderByDesc(AgentKnowledgeRelease::getId)); }
    private void applyReleaseState(AgentKnowledgeDocument d, AgentKnowledgeVersion v, AgentKnowledgeRelease r, int p) {
        d.setRolloutPercent(p); d.setStatus(r.getStatus());
        if (p >= 100) { closePublishedReleases(d.getId(), r.getId()); d.setPublishedVersionId(v.getId()); d.setCandidateVersionId(null); }
        else d.setCandidateVersionId(v.getId());
        documentMapper.updateById(d); v.setStatus(r.getStatus()); v.setPublishedAt(LocalDateTime.now()); versionMapper.updateById(v); knowledgeService.activateVersion(d, v, p);
    }
    /** 统一创建草稿，确保复制和“编辑当前启用版本”均保留来源版本且只记录一次审计。 */
    private AgentKnowledgeVersion createDraft(Long documentId, AgentKnowledgeVersionSaveRequestDTO request, Long sourceVersionId, String operationType, String beforeSummary) {
        AgentKnowledgeDocument d = getDocument(documentId); validateContent(request == null ? null : request.content());
        AgentKnowledgeVersion v = new AgentKnowledgeVersion(); v.setDocumentId(d.getId()); v.setSourceVersionId(sourceVersionId);
        Integer next = versionMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeVersion>().eq(AgentKnowledgeVersion::getDocumentId, d.getId()).orderByDesc(AgentKnowledgeVersion::getVersionNo).last("LIMIT 1")).stream().findFirst().map(x -> x.getVersionNo() + 1).orElse(1);
        applyContent(v, request.content()); v.setVersionNo(next); v.setStatus(DRAFT); v.setCreateBy(operatorName()); v.setUpdateBy(operatorName()); versionMapper.insert(v);
        updateDocumentMetadata(d, request);
        // 已启用版本继续提供线上检索；新草稿不能把文档运行状态降为“草稿”。
        if (d.getPublishedVersionId() == null) d.setStatus(DRAFT);
        documentMapper.updateById(d); audit(operationType, d.getId(), v.getId(), null, "success", beforeSummary, summary(v)); return v;
    }
    private void updateDocumentMetadata(AgentKnowledgeDocument d, AgentKnowledgeVersionSaveRequestDTO r) { if (r != null && StringUtils.hasText(r.documentName())) d.setDocumentName(r.documentName().trim()); if (r != null && r.description() != null) d.setDescription(r.description().trim()); d.setUpdateBy(operatorName()); }
    private void applyContent(AgentKnowledgeVersion v, String c) { v.setContent(c.trim()); v.setContentHash(sha256(v.getContent())); v.setContentLength(v.getContent().length()); v.setIndexStatus("not_indexed"); }
    private AgentKnowledgeRelease getRelease(Long id) { AgentKnowledgeRelease r = releaseMapper.selectById(id); if (r == null) throw new ServiceException("知识库发布记录不存在"); getDocument(r.getDocumentId()); return r; }
    private void require(AgentKnowledgeVersion v, String status) { if (!status.equals(v.getStatus())) throw new ServiceException("当前版本状态不允许此操作"); }
    private void requireIndexed(AgentKnowledgeVersion v) { if (v == null || !INDEXED.equals(v.getIndexStatus())) throw new ServiceException("知识库版本索引不完整"); }
    private void rejectDuplicateCanary(AgentKnowledgeDocument d, AgentKnowledgeVersion v) {
        List<AgentKnowledgeRelease> active = releaseMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeRelease>().eq(AgentKnowledgeRelease::getDocumentId, d.getId()).eq(AgentKnowledgeRelease::getStatus, CANARY));
        if (!active.isEmpty()) throw new ServiceException("当前知识库已有灰度发布，请先完成或暂停灰度");
        if (Objects.equals(d.getPublishedVersionId(), v.getId())) throw new ServiceException("当前版本已经是生产版本");
    }
    private void closePublishedReleases(Long documentId, Long currentReleaseId) {
        List<AgentKnowledgeRelease> active = releaseMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeRelease>().eq(AgentKnowledgeRelease::getDocumentId, documentId).eq(AgentKnowledgeRelease::getStatus, PUBLISHED));
        for (AgentKnowledgeRelease release : active) { if (!Objects.equals(release.getId(), currentReleaseId)) { release.setStatus("superseded"); release.setEndsAt(LocalDateTime.now()); releaseMapper.updateById(release); } }
    }
    private int validatePercent(Integer p) { int v = p == null ? 1 : p; if (v != 1 && v != 10 && v != 50 && v != 100) throw new ServiceException("灰度比例只支持 1%、10%、50%、100%"); return v; }
    private void validateContent(String c) { if (!StringUtils.hasText(c)) throw new ServiceException("知识库内容不能为空"); if (c.length() > 2_000_000) throw new ServiceException("知识库内容不能超过 200 万字符"); if (!c.contains("##")) throw new ServiceException("知识库至少需要包含一个二级 Markdown 标题"); }
    private String sha256(String c) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(c.getBytes(StandardCharsets.UTF_8))); } catch (Exception e) { throw new ServiceException("无法生成知识库版本摘要"); } }
    private String summary(AgentKnowledgeVersion v) { return v == null ? null : v.getStatus() + ":" + v.getContentHash() + ":" + v.getContentLength(); }
    private Long operatorId() { try { return SecurityUtils.getUserId(); } catch (RuntimeException e) { return 0L; } }
    private String operatorName() { try { return SecurityUtils.getUsername(); } catch (RuntimeException e) { return "system"; } }
    private void audit(String type, Long d, Long v, Long r, String result, String before, String after) { AgentKnowledgeOperationLog l = new AgentKnowledgeOperationLog(); l.setDocumentId(d); l.setVersionId(v); l.setReleaseId(r); l.setOperationType(type); l.setOperationResult(result); l.setBeforeSummary(before); l.setAfterSummary(after); if ("failed".equals(result)) l.setErrorMessage(after); l.setOperatorId(operatorId()); l.setOperatorName(operatorName()); operationLogMapper.insert(l); }
}
