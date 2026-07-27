package com.ruoyi.agent.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 持久化到 Redis 的知识索引清单。
 */
public class KnowledgeIndexManifest implements Serializable {

    private String documentVersion;
    private int documentCount;
    private Instant indexedAt;
    private List<String> documentIds;

    /**
     * Fastjson 从 Redis 历史缓存反序列化时需要无参构造器。
     * 使用普通 POJO 避开其 ASM 对 Java record 在部分运行环境下生成校验错误的问题，
     * 同时保留原有字段名，确保已经写入 Redis 的清单可以直接读取。
     */
    public KnowledgeIndexManifest() {
    }

    public KnowledgeIndexManifest(String documentVersion, int documentCount, Instant indexedAt, List<String> documentIds) {
        this.documentVersion = documentVersion;
        this.documentCount = documentCount;
        this.indexedAt = indexedAt;
        this.documentIds = documentIds;
    }

    public String documentVersion() {
        return documentVersion;
    }

    public int documentCount() {
        return documentCount;
    }

    public Instant indexedAt() {
        return indexedAt;
    }

    public List<String> documentIds() {
        return documentIds;
    }
}
