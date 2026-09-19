package com.ruoyi.ai.entity.domain;

import java.time.Instant;

/** 当前应用进程内最近一次知识文档入库的状态快照。 */
public record KnowledgeIndexStatus(boolean indexed, String documentVersion, int documentCount, Instant indexedAt,
                                   String activeVersion, int rolloutPercent, String indexStatus,
                                   Long versionId, boolean manifestValid, boolean active) {

    public KnowledgeIndexStatus(boolean indexed, String documentVersion, int documentCount, Instant indexedAt) {
        this(indexed, documentVersion, documentCount, indexedAt, documentVersion, 0,
            indexed ? "indexed" : "not_indexed", null, indexed, indexed);
    }

    public static KnowledgeIndexStatus notIndexed() {
        return new KnowledgeIndexStatus(false, null, 0, null, null, 0, "not_indexed", null, false, false);
    }
}
