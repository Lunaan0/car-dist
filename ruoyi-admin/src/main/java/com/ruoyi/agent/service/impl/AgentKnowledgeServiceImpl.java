package com.ruoyi.agent.service.impl;

import com.ruoyi.agent.config.AgentProperties;
import com.ruoyi.agent.entity.AgentKnowledgeDocument;
import com.ruoyi.agent.entity.AgentKnowledgeVersion;
import com.ruoyi.agent.mapper.AgentKnowledgeDocumentMapper;
import com.ruoyi.agent.mapper.AgentKnowledgeVersionMapper;
import com.ruoyi.agent.model.KnowledgeChunk;
import com.ruoyi.agent.model.KnowledgeFragment;
import com.ruoyi.agent.model.KnowledgeIndexManifest;
import com.ruoyi.agent.model.KnowledgeIndexStatus;
import com.ruoyi.agent.service.IAgentKnowledgeService;
import com.ruoyi.common.core.redis.RedisCache;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.utils.SecurityUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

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
    private static final String ACTIVE_KEY = "agent:knowledge:active";

    private final VectorStore vectorStore;
    private final AgentProperties properties;
    private final RedisCache redisCache;
    private final AgentKnowledgeDocumentMapper documentMapper;
    private final AgentKnowledgeVersionMapper versionMapper;
    private volatile KnowledgeIndexStatus status = KnowledgeIndexStatus.notIndexed();

    @Autowired
    public AgentKnowledgeServiceImpl(VectorStore vectorStore, AgentProperties properties, RedisCache redisCache,
                                     AgentKnowledgeDocumentMapper documentMapper, AgentKnowledgeVersionMapper versionMapper) {
        this.vectorStore = vectorStore;
        this.properties = properties;
        this.redisCache = redisCache;
        this.documentMapper = documentMapper;
        this.versionMapper = versionMapper;
    }

    /** 兼容仅使用 classpath 知识库的历史测试和集成调用。 */
    public AgentKnowledgeServiceImpl(VectorStore vectorStore, AgentProperties properties, RedisCache redisCache) {
        this(vectorStore, properties, redisCache, null, null);
    }

    @Override
    public synchronized KnowledgeIndexStatus reindex() {
        return rebuildIndex(loadPreparedIndexData());
    }

    @Override
    public synchronized KnowledgeIndexStatus ensureIndexed() {
        try {
            if (documentMapper == null || versionMapper == null) throw new IllegalStateException("knowledge database unavailable");
            AgentKnowledgeDocument configured = documentMapper.selectOne(new LambdaQueryWrapper<AgentKnowledgeDocument>()
                .eq(AgentKnowledgeDocument::getDocumentKey, RESOURCE_NAME.replace(".md", ""))
                .last("LIMIT 1"));
            if (configured != null && configured.getPublishedVersionId() != null) {
                AgentKnowledgeVersion version = versionMapper.selectById(configured.getPublishedVersionId());
                if (version != null) {
                    if (!StringUtils.hasText(version.getContent())) {
                        version.setContent(properties.getKnowledgeContent());
                        version.setContentHash(sha256(version.getContent()));
                        version.setContentLength(version.getContent().length());
                        version.setStatus("published");
                        version.setIndexStatus("not_indexed");
                        versionMapper.updateById(version);
                    }
                    if (!"indexed".equals(version.getIndexStatus())) indexVersion(version);
                    activateVersion(configured, version, configured.getRolloutPercent() == null ? 0 : configured.getRolloutPercent());
                    return status;
                }
            }
            if (configured != null && configured.getPublishedVersionId() == null) {
                // 迁移脚本只写入文档元数据，首次启动幂等导入 classpath 内容作为版本 1。
                String content = properties.getKnowledgeContent();
                AgentKnowledgeVersion initial = new AgentKnowledgeVersion();
                initial.setDocumentId(configured.getId());
                initial.setVersionNo(1);
                initial.setContent(content);
                initial.setContentHash(sha256(content));
                initial.setContentLength(content.length());
                initial.setStatus("published");
                initial.setIndexStatus("not_indexed");
                initial.setCreateBy("system");
                initial.setUpdateBy("system");
                versionMapper.insert(initial);
                configured.setPublishedVersionId(initial.getId());
                configured.setStatus("published");
                configured.setRolloutPercent(0);
                documentMapper.updateById(configured);
                indexVersion(initial);
                activateVersion(configured, initial, 0);
                return status;
            }
        } catch (RuntimeException ignored) {
            // 数据库迁移尚未执行时保留 classpath 文档作为启动兜底。
        }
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
        Long userId = null;
        try { userId = SecurityUtils.getUserId(); } catch (RuntimeException ignored) { }
        return search(question, userId);
    }

    @Override
    public List<KnowledgeFragment> search(String question, Long userId) {
        if (!StringUtils.hasText(question)) {
            return List.of();
        }
        String version = resolveVersion(userId);
        return searchByVersion(question, version);
    }

    @Override
    public List<KnowledgeFragment> searchVersion(String question, String documentVersion) {
        if (!StringUtils.hasText(question)) return List.of();
        return searchByVersion(question, documentVersion);
    }

    private List<KnowledgeFragment> searchByVersion(String question, String version) {
        AgentProperties.Rag rag = properties.getRag();
        return vectorStore.similaritySearch(SearchRequest.builder()
                .query(question)
                .topK(Math.max(rag.getTopK() * 5, 20))
                .similarityThreshold(rag.getSimilarityThreshold())
                .build())
            .stream()
            .filter(document -> version == null || Objects.equals(version, String.valueOf(document.getMetadata().get("document_version"))))
            .limit(rag.getTopK())
            .map(document -> new KnowledgeFragment(document.getId(),
                String.valueOf(document.getMetadata().getOrDefault("title", "未分类知识")),
                document.getText(),
                document.getScore() == null ? 0D : document.getScore(),
                String.valueOf(document.getMetadata().getOrDefault("document_version", "")),
                String.valueOf(document.getMetadata().getOrDefault("source", RESOURCE_NAME))))
            .toList();
    }

    @Override
    public KnowledgeIndexStatus getStatus() {
        return status;
    }

    @Override
    public synchronized void indexVersion(AgentKnowledgeVersion version) {
        if (version == null || !StringUtils.hasText(version.getContent())) throw new IllegalStateException("知识库版本内容为空");
        String hash = version.getContentHash();
        if (!StringUtils.hasText(hash)) hash = sha256(version.getContent());
        PreparedIndexData prepared = prepare(version.getContent(), hash);
        KnowledgeIndexManifest manifest = redisCache.getCacheObject(INDEX_MANIFEST_KEY + ":" + hash);
        if (manifest == null || manifest.documentCount() != prepared.documents().size()) {
            indexInBatches(prepared.documents(), prepared.batchSize());
            manifest = new KnowledgeIndexManifest(hash, prepared.documents().size(), Instant.now(),
                prepared.documents().stream().map(Document::getId).toList());
            redisCache.setCacheObject(INDEX_MANIFEST_KEY + ":" + hash, manifest);
        }
        version.setContentHash(hash);
        version.setChunkCount(prepared.documents().size());
        version.setIndexStatus("indexed");
        version.setStatus("indexed");
        version.setIndexName("rag-knowledge-index");
        version.setIndexPrefix("rag:document:");
        version.setIndexedAt(java.time.LocalDateTime.now());
        if (versionMapper != null) versionMapper.updateById(version);
        status = new KnowledgeIndexStatus(true, hash, prepared.documents().size(), Instant.now(), hash, 0, "indexed");
    }

    @Override
    public void activateVersion(AgentKnowledgeDocument document, AgentKnowledgeVersion version, int rolloutPercent) {
        if (version == null) throw new IllegalStateException("知识库版本不存在");
        String stable = document.getPublishedVersionId() == null || versionMapper == null ? version.getContentHash() : versionMapper.selectById(document.getPublishedVersionId()).getContentHash();
        // 100% 发布后候选版本成为稳定版本；灰度期间稳定版本始终保持不变。
        if (rolloutPercent >= 100) {
            stable = version.getContentHash();
        }
        Map<String, Object> active = Map.of("stableVersion", stable,
            "candidateVersion", rolloutPercent >= 100 ? "" : version.getContentHash(),
            "rolloutPercent", rolloutPercent);
        redisCache.setCacheObject(ACTIVE_KEY + ":" + document.getDocumentKey(), active);
        status = new KnowledgeIndexStatus(true, stable, version.getChunkCount() == null ? 0 : version.getChunkCount(), Instant.now(), version.getContentHash(), rolloutPercent, version.getIndexStatus());
    }

    private KnowledgeIndexStatus rebuildIndex(PreparedIndexData prepared) {
        // 旧索引保留，先写入新版本再切换指针，避免重建期间客服无知识可用。
        indexInBatches(prepared.documents(), prepared.batchSize());
        Instant indexedAt = Instant.now();
        KnowledgeIndexManifest newManifest = new KnowledgeIndexManifest(
            prepared.version(),
            prepared.documents().size(),
            indexedAt,
            prepared.documents().stream().map(Document::getId).toList());
        redisCache.setCacheObject(INDEX_MANIFEST_KEY, newManifest);
        redisCache.setCacheObject(ACTIVE_KEY + ":" + RESOURCE_NAME.replace(".md", ""),
            Map.of("stableVersion", prepared.version(), "candidateVersion", "", "rolloutPercent", 0));
        status = new KnowledgeIndexStatus(true, newManifest.documentVersion(), newManifest.documentCount(), newManifest.indexedAt());
        return status;
    }

    private PreparedIndexData loadPreparedIndexData() {
        String markdown = properties.getKnowledgeContent();
        String version = sha256(markdown);
        AgentProperties.Rag rag = properties.getRag();
        return prepare(markdown, version);
    }

    private PreparedIndexData prepare(String markdown, String version) {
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
                "document_key", RESOURCE_NAME.replace(".md", ""),
                "document_version", version)))
            .toList();
        return new PreparedIndexData(version, documents, rag.getEmbeddingBatchSize());
    }

    @SuppressWarnings("unchecked")
    private String resolveVersion(Long userId) {
        try {
            Map<String, Object> active = redisCache.getCacheObject(ACTIVE_KEY + ":" + RESOURCE_NAME.replace(".md", ""));
            if (active == null) return null;
            String stable = String.valueOf(active.get("stableVersion"));
            String candidate = String.valueOf(active.get("candidateVersion"));
            int percent = Integer.parseInt(String.valueOf(active.getOrDefault("rolloutPercent", 0)));
            if (userId != null && candidate != null && !"null".equals(candidate)
                && Math.floorMod((RESOURCE_NAME + ":" + userId).hashCode(), 100) < percent) return candidate;
            return stable;
        } catch (RuntimeException ignored) { return null; }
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
