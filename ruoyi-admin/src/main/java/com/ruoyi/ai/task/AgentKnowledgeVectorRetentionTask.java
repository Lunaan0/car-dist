package com.ruoyi.ai.task;

import com.ruoyi.ai.service.AgentKnowledgeRetentionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每日回收超出保留范围的已发布知识向量；默认关闭，需先检查预览结果再启用。 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agent.rag.retention", name = "cleanup-enabled", havingValue = "true")
public class AgentKnowledgeVectorRetentionTask {

    private final AgentKnowledgeRetentionService retentionService;

    public AgentKnowledgeVectorRetentionTask(AgentKnowledgeRetentionService retentionService) {
        this.retentionService = retentionService;
    }

    @Scheduled(cron = "${agent.rag.retention.cleanup-cron:0 0 3 * * ?}")
    public void cleanExpiredKnowledgeVectors() {
        try {
            AgentKnowledgeRetentionService.CleanupSummary summary = retentionService.cleanupExpiredVectors();
            log.info("知识库向量生命周期清理完成 groupsCleaned={} vectorsDeleted={} failures={}",
                summary.groupsCleaned(), summary.vectorsDeleted(), summary.failures());
        } catch (RuntimeException exception) {
            log.error("知识库向量生命周期清理任务异常", exception);
        }
    }
}
