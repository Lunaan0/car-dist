package com.ruoyi.ai.entity.domain;

/** 后台检索测试返回的命中片段，使用业务版本号而非内部内容哈希。 */
public record KnowledgeSearchHit(String id, String title, String content, double score,
                                 Integer versionNo, String source) {
}
