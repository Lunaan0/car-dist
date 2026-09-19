package com.ruoyi.ai.entity.domain;

/**
 * 当前稳定生效知识库的原始内容与运行时元数据。
 *
 * <p>content 保持数据库中的 Markdown 原文，不在后端拼接展示文案，调用方可据此直接验证
 * 当前线上实际启用的知识版本。</p>
 */
public record KnowledgeCurrentContent(Long documentId, String documentKey, Long versionId, Integer versionNo,
                                      String contentHash, Integer contentLength, String indexStatus,
                                      boolean active, int rolloutPercent, String content) {
}
