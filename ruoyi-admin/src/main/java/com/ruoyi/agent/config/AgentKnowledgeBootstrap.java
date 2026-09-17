package com.ruoyi.agent.config;

import com.ruoyi.agent.service.IAgentKnowledgeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 启动后按需检查客服知识索引；仅在文档版本变化时才触发重新向量化。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agent.rag", name = "auto-index", havingValue = "true", matchIfMissing = true)
public class AgentKnowledgeBootstrap implements ApplicationRunner {

    private final IAgentKnowledgeService knowledgeService;

    public AgentKnowledgeBootstrap(IAgentKnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            knowledgeService.ensureIndexed();
        } catch (RuntimeException exception) {
            // 知识正文可能很长且包含业务规则；启动日志只保留可定位的失败摘要，避免正文随 SQL 参数或堆栈泄露到控制台。
            log.warn("客服知识库自动入库失败，可在依赖恢复后调用重新入库接口，原因={}", exception.getMessage());
        }
    }
}
