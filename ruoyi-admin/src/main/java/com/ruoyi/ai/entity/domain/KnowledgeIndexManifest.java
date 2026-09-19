package com.ruoyi.ai.entity.domain;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 持久化到 Redis 的知识索引清单。
 *
 * <p>项目 Redis 使用 Fastjson 的通用对象序列化器。除读取方法外，必须保留标准
 * JavaBean 写入方法，避免自动类型反序列化后新增的身份字段保留为 {@code null}。</p>
 */
public class KnowledgeIndexManifest implements Serializable {

    private String documentKey;
    private Long documentId;
    private Long versionId;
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

    public KnowledgeIndexManifest(String documentKey, Long documentId, Long versionId, String documentVersion,
                                  int documentCount, Instant indexedAt, List<String> documentIds) {
        this.documentKey = documentKey;
        this.documentId = documentId;
        this.versionId = versionId;
        this.documentVersion = documentVersion;
        this.documentCount = documentCount;
        this.indexedAt = indexedAt;
        this.documentIds = documentIds;
    }

    /** 保留旧缓存对象和历史测试的构造兼容性。 */
    public KnowledgeIndexManifest(String documentVersion, int documentCount, Instant indexedAt, List<String> documentIds) {
        this(null, null, null, documentVersion, documentCount, indexedAt, documentIds);
    }

    public String getDocumentKey() {
        return documentKey;
    }

    public void setDocumentKey(String documentKey) {
        this.documentKey = documentKey;
    }

    public Long getDocumentId() {
        return documentId;
    }

    public void setDocumentId(Long documentId) {
        this.documentId = documentId;
    }

    public Long getVersionId() {
        return versionId;
    }

    public void setVersionId(Long versionId) {
        this.versionId = versionId;
    }

    public String getDocumentVersion() {
        return documentVersion;
    }

    public void setDocumentVersion(String documentVersion) {
        this.documentVersion = documentVersion;
    }

    public int getDocumentCount() {
        return documentCount;
    }

    public void setDocumentCount(int documentCount) {
        this.documentCount = documentCount;
    }

    public Instant getIndexedAt() {
        return indexedAt;
    }

    public void setIndexedAt(Instant indexedAt) {
        this.indexedAt = indexedAt;
    }

    public List<String> getDocumentIds() {
        return documentIds;
    }

    public void setDocumentIds(List<String> documentIds) {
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
