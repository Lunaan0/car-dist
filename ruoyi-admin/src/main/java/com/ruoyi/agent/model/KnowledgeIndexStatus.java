package com.ruoyi.agent.model;

import java.time.Instant;

/** 当前应用进程内最近一次知识文档入库的状态快照。 */
public record KnowledgeIndexStatus(boolean indexed, String documentVersion, int documentCount, Instant indexedAt) {

    public static KnowledgeIndexStatus notIndexed() {
        return new KnowledgeIndexStatus(false, null, 0, null);
    }
}
