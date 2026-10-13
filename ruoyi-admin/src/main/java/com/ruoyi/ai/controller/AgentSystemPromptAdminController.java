package com.ruoyi.ai.controller;

import com.ruoyi.ai.entity.dto.AgentSystemPromptReviewRequestDTO;
import com.ruoyi.ai.entity.dto.AgentSystemPromptSaveRequestDTO;
import com.ruoyi.ai.entity.po.AgentSystemPromptOperationLog;
import com.ruoyi.ai.entity.po.AgentSystemPromptVersion;
import com.ruoyi.ai.service.impl.AgentSystemPromptService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** AI 客服系统提示词的版本编辑、审核、生效与回滚接口。 */
@Tag(name = "AI客服系统提示词", description = "系统提示词版本管理、审核生效与回滚")
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/system-prompt")
public class AgentSystemPromptAdminController extends BaseController {
    private final AgentSystemPromptService promptService;

    @Operation(summary = "查询当前生效系统提示词")
    @PreAuthorize("@ss.hasPermi('agent:prompt:query')")
    @GetMapping("/current")
    public Result<AgentSystemPromptVersion> current() {
        return Result.success(promptService.getCurrentVersion());
    }

    @Operation(summary = "分页查询系统提示词版本")
    @PreAuthorize("@ss.hasPermi('agent:prompt:query')")
    @GetMapping("/versions")
    public TableDataInfo versions() {
        startPage();
        List<AgentSystemPromptVersion> versions = promptService.listVersions();
        return getDataTable(versions);
    }

    @Operation(summary = "查询系统提示词版本正文")
    @PreAuthorize("@ss.hasPermi('agent:prompt:query')")
    @GetMapping("/versions/{versionId}")
    public Result<AgentSystemPromptVersion> version(@PathVariable Long versionId) {
        return Result.success(promptService.getVersion(versionId));
    }

    @Log(title = "AI客服系统提示词创建草稿", businessType = BusinessType.INSERT)
    @Operation(summary = "基于当前生效版本创建草稿")
    @PreAuthorize("@ss.hasPermi('agent:prompt:edit')")
    @PostMapping("/drafts")
    public Result<AgentSystemPromptVersion> createDraft() {
        return Result.success(promptService.createDraft());
    }

    @Log(title = "AI客服系统提示词保存草稿", businessType = BusinessType.UPDATE)
    @Operation(summary = "保存系统提示词草稿")
    @PreAuthorize("@ss.hasPermi('agent:prompt:edit')")
    @PutMapping("/drafts/{versionId}")
    public Result<AgentSystemPromptVersion> updateDraft(@PathVariable Long versionId,
                                                         @Valid @RequestBody AgentSystemPromptSaveRequestDTO request) {
        return Result.success(promptService.updateDraft(versionId, request.content()));
    }

    @Log(title = "AI客服系统提示词提交审核", businessType = BusinessType.UPDATE)
    @Operation(summary = "提交系统提示词审核")
    @PreAuthorize("@ss.hasPermi('agent:prompt:submit')")
    @PostMapping("/versions/{versionId}/submit")
    public Result<AgentSystemPromptVersion> submit(@PathVariable Long versionId) {
        return Result.success(promptService.submit(versionId));
    }

    @Log(title = "AI客服系统提示词审核通过并生效", businessType = BusinessType.UPDATE)
    @Operation(summary = "审核通过并立即生效")
    @PreAuthorize("@ss.hasPermi('agent:prompt:review')")
    @PostMapping("/versions/{versionId}/approve")
    public Result<AgentSystemPromptVersion> approve(@PathVariable Long versionId,
            @Valid @RequestBody(required = false) AgentSystemPromptReviewRequestDTO request) {
        return Result.success(promptService.approve(versionId, request == null ? null : request.opinion()));
    }

    @Log(title = "AI客服系统提示词审核退回", businessType = BusinessType.UPDATE)
    @Operation(summary = "审核退回系统提示词草稿")
    @PreAuthorize("@ss.hasPermi('agent:prompt:review')")
    @PostMapping("/versions/{versionId}/reject")
    public Result<AgentSystemPromptVersion> reject(@PathVariable Long versionId,
            @Valid @RequestBody(required = false) AgentSystemPromptReviewRequestDTO request) {
        return Result.success(promptService.reject(versionId, request == null ? null : request.opinion()));
    }

    @Log(title = "AI客服系统提示词版本回滚", businessType = BusinessType.UPDATE)
    @Operation(summary = "回滚到历史已发布版本")
    @PreAuthorize("@ss.hasPermi('agent:prompt:rollback')")
    @PostMapping("/versions/{versionId}/rollback")
    public Result<AgentSystemPromptVersion> rollback(@PathVariable Long versionId) {
        return Result.success(promptService.rollback(versionId));
    }

    @Operation(summary = "分页查询系统提示词操作日志")
    @PreAuthorize("@ss.hasPermi('agent:prompt:log')")
    @GetMapping("/operation-logs")
    public TableDataInfo operationLogs() {
        startPage();
        List<AgentSystemPromptOperationLog> logs = promptService.listOperationLogs();
        return getDataTable(logs);
    }
}
