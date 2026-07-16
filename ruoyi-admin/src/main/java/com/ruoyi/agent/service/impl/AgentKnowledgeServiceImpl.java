package com.ruoyi.agent.service.impl;

import com.ruoyi.agent.config.AgentProperties;
import com.ruoyi.agent.model.KnowledgeChunk;
import com.ruoyi.agent.model.KnowledgeFragment;
import com.ruoyi.agent.model.KnowledgeIndexManifest;
import com.ruoyi.agent.model.KnowledgeIndexStatus;
import com.ruoyi.agent.service.IAgentKnowledgeService;
import com.ruoyi.common.core.redis.RedisCache;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Redis Stack 向量知识库的入库与检索服务。
 *
 * <p>为了避免每次应用启动都重复调用 embedding 接口，这里会把最近一次成功入库的
 * 文档版本和 chunk 清单持久化到 Redis。版本未变化时直接跳过；只有知识文档内容变化时，
 * 才会删除旧 chunk 并写入新版本向量。</p>
 */
@Service
public class AgentKnowledgeServiceImpl implements IAgentKnowledgeService {

    private static final String RESOURCE_NAME = "customer-service-business-knowledge.md";
    private static final String INDEX_MANIFEST_KEY = "agent:knowledge:index-manifest";

    private final VectorStore vectorStore;
    private final AgentProperties properties;
    private final RedisCache redisCache;
    private volatile KnowledgeIndexStatus status = KnowledgeIndexStatus.notIndexed();

    public AgentKnowledgeServiceImpl(VectorStore vectorStore, AgentProperties properties, RedisCache redisCache) {
        this.vectorStore = vectorStore;
        this.properties = properties;
        this.redisCache = redisCache;
    }

    @Override
    public synchronized KnowledgeIndexStatus reindex() {
        return rebuildIndex(loadPreparedIndexData());
    }

    @Override
    public synchronized KnowledgeIndexStatus ensureIndexed() {
        PreparedIndexData prepared = loadPreparedIndexData();
        KnowledgeIndexManifest manifest = redisCache.getCacheObject(INDEX_MANIFEST_KEY);
        if (manifest != null && Objects.equals(manifest.documentVersion(), prepared.version())) {
            status = new KnowledgeIndexStatus(true, manifest.documentVersion(), manifest.documentCount(), manifest.indexedAt());
            return status;
        }
        return rebuildIndex(prepared);
    }

    @Override
    public List<KnowledgeFragment> search(String question) {
        if (!StringUtils.hasText(question)) {
            return List.of();
        }
        AgentProperties.Rag rag = properties.getRag();
        return vectorStore.similaritySearch(SearchRequest.builder()
                .query(question)
                .topK(rag.getTopK())
                .similarityThreshold(rag.getSimilarityThreshold())
                .build())
            .stream()
            .map(document -> new KnowledgeFragment(document.getId(),
                String.valueOf(document.getMetadata().getOrDefault("title", "未分类知识")),
                document.getText(),
                document.getScore() == null ? 0D : document.getScore()))
            .toList();
    }

    @Override
    public KnowledgeIndexStatus getStatus() {
        return status;
    }

    private KnowledgeIndexStatus rebuildIndex(PreparedIndexData prepared) {
        KnowledgeIndexManifest oldManifest = redisCache.getCacheObject(INDEX_MANIFEST_KEY);
        if (oldManifest != null && !CollectionUtils.isEmpty(oldManifest.documentIds())) {
            vectorStore.delete(oldManifest.documentIds());
        }
        indexInBatches(prepared.documents(), prepared.batchSize());
        Instant indexedAt = Instant.now();
        KnowledgeIndexManifest newManifest = new KnowledgeIndexManifest(
            prepared.version(),
            prepared.documents().size(),
            indexedAt,
            prepared.documents().stream().map(Document::getId).toList());
        redisCache.setCacheObject(INDEX_MANIFEST_KEY, newManifest);
        status = new KnowledgeIndexStatus(true, newManifest.documentVersion(), newManifest.documentCount(), newManifest.indexedAt());
        return status;
    }

    private PreparedIndexData loadPreparedIndexData() {
        String markdown = properties.getKnowledgeContent();
        String version = sha256(markdown);
        AgentProperties.Rag rag = properties.getRag();
        List<KnowledgeChunk> chunks = AgentKnowledgeDocumentSplitter.split(
            markdown,
            RESOURCE_NAME,
            version,
            rag.getChunkSize(),
            rag.getChunkOverlap());
        List<Document> documents = chunks.stream()
            .map(chunk -> new Document(chunk.id(), chunk.content(), Map.of(
                "source", RESOURCE_NAME,
                "title", chunk.title(),
                "document_version", version)))
            .toList();
        return new PreparedIndexData(version, documents, rag.getEmbeddingBatchSize());
    }

    /**
     * 按嵌入模型单批上限分批写入向量库，避免一次性提交超出供应商限制。
     */
    private void indexInBatches(List<Document> documents, int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalStateException("知识库向量化批次大小必须大于 0");
        }
        for (int start = 0; start < documents.size(); start += batchSize) {
            int end = Math.min(start + batchSize, documents.size());
            vectorStore.add(documents.subList(start, end));
        }
    }

    private String sha256(String content) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte value : bytes) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("无法生成知识文档版本", exception);
        }
    }

    private record PreparedIndexData(String version, List<Document> documents, int batchSize) {
    }
}
