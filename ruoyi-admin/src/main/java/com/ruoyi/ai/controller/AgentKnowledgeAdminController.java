package com.ruoyi.ai.controller;

import com.ruoyi.ai.entity.po.AgentKnowledgeDocument;
import com.ruoyi.ai.entity.po.AgentKnowledgeRelease;
import com.ruoyi.ai.entity.po.AgentKnowledgeVersion;
import com.ruoyi.ai.entity.domain.KnowledgeIndexStatus;
import com.ruoyi.ai.entity.domain.KnowledgeCurrentContent;
import com.ruoyi.ai.entity.domain.KnowledgeSearchHit;
import com.ruoyi.ai.entity.domain.KnowledgeVectorRetentionPreview;
import com.ruoyi.ai.entity.dto.AgentKnowledgeReleaseRequestDTO;
import com.ruoyi.ai.entity.dto.AgentKnowledgeReviewRequestDTO;
import com.ruoyi.ai.entity.dto.AgentKnowledgeSearchRequestDTO;
import com.ruoyi.ai.entity.dto.AgentKnowledgeVersionSaveRequestDTO;
import com.ruoyi.ai.service.IAgentKnowledgeAdminService;
import com.ruoyi.ai.service.IAgentKnowledgeService;
import com.ruoyi.ai.service.AgentKnowledgeRetentionService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** AI 客服知识库后台配置、审核、索引和版本发布接口。 */
@Tag(name = "AI客服知识库", description = "知识库版本编辑、审核、索引、发布与回滚")
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/knowledge")
public class AgentKnowledgeAdminController extends BaseController {
    private final IAgentKnowledgeAdminService adminService;
    private final IAgentKnowledgeService knowledgeService;
    private final AgentKnowledgeRetentionService retentionService;

    @Operation(summary = "查询知识库文档列表") @PreAuthorize("@ss.hasPermi('agent:knowledge:list')") @GetMapping("/documents")
    public Result<List<AgentKnowledgeDocument>> documents() { return Result.success(adminService.listDocuments()); }
    @Operation(summary = "查询知识库文档详情") @PreAuthorize("@ss.hasPermi('agent:knowledge:query')") @GetMapping("/{documentId}")
    public Result<AgentKnowledgeDocument> document(@PathVariable Long documentId) { return Result.success(adminService.getDocument(documentId)); }
    @Operation(summary = "查询文档版本列表") @PreAuthorize("@ss.hasPermi('agent:knowledge:query')") @GetMapping("/{documentId}/versions")
    public Result<List<AgentKnowledgeVersion>> versions(@PathVariable Long documentId) { return Result.success(adminService.listVersions(documentId)); }
    @Operation(summary = "查询文档发布记录") @PreAuthorize("@ss.hasPermi('agent:knowledge:query')") @GetMapping("/{documentId}/releases")
    public Result<List<AgentKnowledgeRelease>> releases(@PathVariable Long documentId) { return Result.success(adminService.listReleases(documentId)); }
    @Operation(summary = "查询版本正文") @PreAuthorize("@ss.hasPermi('agent:knowledge:query')") @GetMapping("/versions/{versionId}")
    public Result<AgentKnowledgeVersion> version(@PathVariable Long versionId) { return Result.success(adminService.getVersion(versionId)); }
    @Log(title = "AI客服知识库新建草稿", businessType = BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('agent:knowledge:add')") @PostMapping("/{documentId}/versions")
    public Result<AgentKnowledgeVersion> add(@PathVariable Long documentId, @RequestBody AgentKnowledgeVersionSaveRequestDTO request) { return Result.success(adminService.saveDraft(documentId, request)); }
    @Log(title = "AI客服知识库编辑草稿", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:edit')") @PutMapping("/versions/{versionId}")
    public Result<AgentKnowledgeVersion> edit(@PathVariable Long versionId, @RequestBody AgentKnowledgeVersionSaveRequestDTO request) { return Result.success(adminService.updateDraft(versionId, request)); }
    @Log(title = "AI客服知识库复制版本", businessType = BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('agent:knowledge:add')") @PostMapping("/versions/{versionId}/copy")
    public Result<AgentKnowledgeVersion> copy(@PathVariable Long versionId) { return Result.success(adminService.copyVersion(versionId)); }
    @Log(title = "AI客服知识库编辑当前启用版本", businessType = BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('agent:knowledge:edit')") @PostMapping("/{documentId}/versions/from-published")
    public Result<AgentKnowledgeVersion> createDraftFromPublished(@PathVariable Long documentId) { return Result.success(adminService.createDraftFromPublished(documentId)); }
    @Log(title = "AI客服知识库提交审核", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:submit')") @PostMapping("/versions/{versionId}/submit")
    public Result<Void> submit(@PathVariable Long versionId) { adminService.submit(versionId); return Result.success(); }
    @Log(title = "AI客服知识库审核通过", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:review')") @PostMapping("/versions/{versionId}/approve")
    public Result<Void> approve(@PathVariable Long versionId, @RequestBody(required = false) AgentKnowledgeReviewRequestDTO request) { adminService.approve(versionId, request); return Result.success(); }
    @Log(title = "AI客服知识库审核拒绝", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:review')") @PostMapping("/versions/{versionId}/reject")
    public Result<Void> reject(@PathVariable Long versionId, @RequestBody(required = false) AgentKnowledgeReviewRequestDTO request) { adminService.reject(versionId, request); return Result.success(); }
    @Log(title = "AI客服知识库构建索引", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:index')") @PostMapping("/versions/{versionId}/index")
    public Result<AgentKnowledgeVersion> index(@PathVariable Long versionId) { return Result.success(adminService.index(versionId)); }
    @Log(title = "AI客服知识库发布", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:release')") @PostMapping("/versions/{versionId}/release")
    public Result<AgentKnowledgeRelease> release(@PathVariable Long versionId, @RequestBody(required = false) AgentKnowledgeReleaseRequestDTO request) { return Result.success(adminService.release(versionId, request)); }
    @Log(title = "AI客服知识库扩大灰度", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:promote')") @PostMapping("/releases/{releaseId}/promote")
    public Result<AgentKnowledgeRelease> promote(@PathVariable Long releaseId, @RequestBody(required = false) AgentKnowledgeReleaseRequestDTO request) { return Result.success(adminService.promote(releaseId, request)); }
    @Log(title = "AI客服知识库暂停灰度", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:pause')") @PostMapping("/releases/{releaseId}/pause")
    public Result<AgentKnowledgeRelease> pause(@PathVariable Long releaseId) { return Result.success(adminService.pause(releaseId)); }
    @Log(title = "AI客服知识库回滚", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('agent:knowledge:rollback')") @PostMapping("/releases/{releaseId}/rollback")
    public Result<AgentKnowledgeRelease> rollback(@PathVariable Long releaseId, @RequestBody(required = false) AgentKnowledgeReleaseRequestDTO request) { return Result.success(adminService.rollback(releaseId, request)); }
    @Operation(summary = "查询知识库运行状态") @PreAuthorize("@ss.hasPermi('agent:knowledge:query')") @GetMapping("/runtime-status")
    public Result<KnowledgeIndexStatus> runtimeStatus() { return Result.success(knowledgeService.getStatus()); }
    @Operation(summary = "预览知识库向量清理范围", description = "只读返回超过版本保留期的向量候选与 Redis 命名空间计数，不会执行删除。")
    @PreAuthorize("@ss.hasPermi('agent:knowledge:query')") @GetMapping("/retention-preview")
    public Result<KnowledgeVectorRetentionPreview> retentionPreview() { return Result.success(retentionService.preview()); }
    @Operation(summary = "查询当前生效知识库正文") @PreAuthorize("@ss.hasPermi('agent:knowledge:query')") @GetMapping("/current-content")
    public Result<KnowledgeCurrentContent> currentContent() { return Result.success(knowledgeService.getCurrentContent()); }
    @Operation(summary = "测试指定版本检索") @PreAuthorize("@ss.hasPermi('agent:knowledge:query')") @PostMapping("/test-search")
    public Result<List<KnowledgeSearchHit>> testSearch(@RequestBody AgentKnowledgeSearchRequestDTO request) {
        AgentKnowledgeVersion version = request.versionId() == null ? adminService.getPublishedVersion(request.documentId()) : adminService.getVersion(request.versionId());
        if (request.documentId() != null && !request.documentId().equals(version.getDocumentId())) throw new ServiceException("检索版本不属于当前知识库文档");
        List<KnowledgeSearchHit> hits = knowledgeService.searchVersion(request.question(), version.getContentHash()).stream()
            .map(hit -> new KnowledgeSearchHit(hit.id(), hit.title(), hit.content(), hit.score(), version.getVersionNo(), hit.source())).toList();
        return Result.success(hits);
    }
    @Operation(summary = "查询知识库操作日志") @PreAuthorize("@ss.hasPermi('agent:knowledge:log')") @GetMapping("/operation-logs")
    public TableDataInfo logs(@RequestParam(required = false) Long documentId, @RequestParam(required = false) Long versionId) { startPage(); return getDataTable(adminService.listOperationLogs(documentId, versionId)); }
}
