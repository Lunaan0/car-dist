package com.ruoyi.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Agent 模块统一配置。 */
@Data
@Component
@ConfigurationProperties(prefix = "agent")
public class AgentProperties {

    private Resource systemPromptResource;
    private Resource knowledgeResource;
    private Chat chat = new Chat();
    private Rag rag = new Rag();

    @Data
    public static class Chat {
        /** 模型生成流首片段及相邻片段的最大静默时间；超时后结束本轮并转人工。 */
        private long streamIdleTimeoutSeconds = 60;
    }

    @Data
    public static class Rag {
        /** 限制切片长度，避免将无关业务规则同时注入模型上下文。 */
        /** 为 512 token 上限的中文嵌入模型留出分词余量，避免 400 参数错误。 */
        private int chunkSize = 350;
        private int chunkOverlap = 50;
        private int topK = 4;
        /** 排除低相似度片段，降低模型依据无关内容作答的风险。 */
        private double similarityThreshold = 0.50;
        /** 自动入库失败只记录日志，不影响订单等主业务模块启动。 */
        private boolean autoIndex = true;

        /**
         * 单次调用嵌入模型时提交的最大文本数。
         *
         * <p>供应商的批量上限可能随模型变化；默认每批提交 10 条文本，并允许通过配置调整。</p>
         */
        private int embeddingBatchSize = 10;
        private String embeddingModelId = "BAAI/bge-large-zh-v1.5";
        /** Redis 向量索引配置的唯一来源，避免 YAML 与 Java 常量漂移。 */
        private String vectorIndexName = "rag-knowledge-index-v3";
        private String vectorPrefix = "rag:document:v3:";
        private Retention retention = new Retention();

        /** 已发布知识向量的保留策略；新环境默认只预览，确认候选范围后再开启自动清理。 */
        @Data
        public static class Retention {
            private boolean cleanupEnabled = false;
            /** 当前版本加最近历史版本的总保留数。 */
            private int keepPublishedVersions = 3;
            /** 版本退出线上后至少经过的天数，才允许进入清理候选。 */
            private int minimumSupersededAgeDays = 30;
            private String cleanupCron = "0 0 3 * * ?";
            private int cleanupBatchSize = 100;
        }
    }

    public String getSystemPrompt() {
        return readResource(systemPromptResource, "system prompt", true);
    }

    /** 初始化提示词版本时读取原始文件，保留 Markdown、HTML 标记和文件末尾换行。 */
    public String getSystemPromptSource() {
        return readResource(systemPromptResource, "system prompt", false);
    }

    /** 知识正文放在 Markdown 资源中，便于运营更新规则后重新入库。 */
    public String getKnowledgeContent() {
        return readResource(knowledgeResource, "knowledge document", true);
    }

    private String readResource(Resource resource, String resourceName, boolean trim) {
        if (resource == null) throw new IllegalStateException("Agent " + resourceName + " resource is not configured");
        try (var inputStream = resource.getInputStream()) {
            String content = StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8);
            return trim ? content.trim() : content;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read Agent " + resourceName, exception);
        }
    }
}
