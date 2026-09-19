package com.ruoyi.ai.entity.domain;

/** 向量检索命中的知识片段，score 为向量库返回的相似度分数。 */
public record KnowledgeFragment(String id, String title, String content, double score,
                                String documentVersion, String source) {
    public KnowledgeFragment(String id, String title, String content, double score) {
        this(id, title, content, score, null, null);
    }
}
