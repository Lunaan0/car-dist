package com.ruoyi.agent.controller;

import com.ruoyi.agent.model.KnowledgeIndexStatus;
import com.ruoyi.agent.service.IAgentKnowledgeService;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

/** 静态客服知识文档的重建与状态查询接口。 */
@Tag(name = "知识库", description = "RAG 知识索引管理接口")
@RestController
@RequestMapping("/agent/knowledge")
public class AgentKnowledgeController {
    private final IAgentKnowledgeService knowledgeService;
    public AgentKnowledgeController(IAgentKnowledgeService knowledgeService) { this.knowledgeService = knowledgeService; }

    /** 运营更新业务规则后，重新读取 Markdown 资源并写入向量索引。 */
    @Operation(summary = "重建客服知识索引")
    @PreAuthorize("@ss.hasPermi('agent:knowledge:reindex')")
    @PostMapping("/reindex")
    public Result<KnowledgeIndexStatus> reindex() { return Result.success(knowledgeService.reindex()); }

    @Operation(summary = "查询当前知识索引状态")
    @PreAuthorize("@ss.hasPermi('agent:knowledge:query')")
    @GetMapping("/status")
    public Result<KnowledgeIndexStatus> status() {
        return Result.success(knowledgeService.getStatus());
    }
}
