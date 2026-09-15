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

/** 当前数据库发布版本的客服知识索引重建与状态查询接口。 */
@Tag(name = "知识库", description = "RAG 知识索引管理接口")
@RestController
@RequestMapping("/agent/knowledge")
public class AgentKnowledgeController {
    private final IAgentKnowledgeService knowledgeService;
    public AgentKnowledgeController(IAgentKnowledgeService knowledgeService) { this.knowledgeService = knowledgeService; }

    /** 兼容旧客户端；实际重建数据库当前发布版本，不再读取 classpath 旧文档。 */
    @Operation(summary = "重建当前发布版本索引")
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
