package com.ruoyi.ai.service.impl;

import com.ruoyi.ai.config.AgentProperties;
import com.ruoyi.ai.config.AgentRedisVectorStoreConfig;
import com.ruoyi.ai.model.entity.AgentKnowledgeDocument;
import com.ruoyi.ai.model.entity.AgentKnowledgeVersion;
import com.ruoyi.ai.mapper.AgentKnowledgeDocumentMapper;
import com.ruoyi.ai.mapper.AgentKnowledgeVersionMapper;
import com.ruoyi.ai.model.domain.KnowledgeChunk;
import com.ruoyi.ai.model.domain.KnowledgeCurrentContent;
import com.ruoyi.ai.model.domain.KnowledgeFragment;
import com.ruoyi.ai.model.domain.KnowledgeIndexManifest;
import com.ruoyi.ai.model.domain.KnowledgeIndexStatus;
import com.ruoyi.ai.service.IAgentKnowledgeService;
import com.ruoyi.ai.utils.AgentKnowledgeDocumentSplitter;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.utils.SecurityUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Redis Stack 向量知识库的入库与检索服务。
 *
 * <p>为了避免每次应用启动都重复调用 embedding 接口，这里会把最近一次成功入库的
 * 文档版本和 chunk 清单持久化到 Redis。版本未变化且清单完整时直接跳过；新版本使用
 * 独立 chunk ID 写入，避免灰度和回滚版本互相覆盖。</p>
 */
@Service
public class AgentKnowledgeServiceImpl implements IAgentKnowledgeService {

    private static final String RESOURCE_NAME = "customer-service-business-knowledge.md";
    private static final String INDEX_MANIFEST_KEY = "agent:knowledge:index-manifest";
    private static final String ACTIVE_KEY = "agent:knowledge:active";
    private static final String VECTOR_INDEX_NAME = AgentRedisVectorStoreConfig.VECTOR_INDEX_NAME;
    private static final String VECTOR_PREFIX = AgentRedisVectorStoreConfig.VECTOR_PREFIX;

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
        AgentKnowledgeVersion published = requirePublishedVersion();
        indexVersionWithFailureMark(published, true);
        AgentKnowledgeDocument document = documentMapper.selectById(published.getDocumentId());
        int rollout = document.getRolloutPercent() == null ? 0 : document.getRolloutPercent();
        if (document.getCandidateVersionId() != null && rollout > 0 && rollout < 100) {
            AgentKnowledgeVersion candidate = versionMapper.selectById(document.getCandidateVersionId());
            if (candidate == null) throw new IllegalStateException("当前灰度版本不存在");
            indexVersion(candidate);
            activateVersion(document, candidate, rollout);
        } else {
            activateVersion(document, published, 0);
        }
        return status;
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
                    if (!StringUtils.hasText(version.getContent())) throw new IllegalStateException("当前发布版本正文为空");
                    if (!isManifestValid(version)) indexVersion(version);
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
            throw new IllegalStateException("当前知识库不存在可用发布版本");
        } catch (RuntimeException exception) {
            // 数据库或 embedding 暂时不可用时保持原活动指针，不得切换到过期 classpath 内容。
            KnowledgeIndexStatus existing = readRuntimeStatus();
            if (existing != null && existing.active()) {
                status = existing;
                return existing;
            }
            throw exception;
        }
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
        if (!StringUtils.hasText(version)) {
            return List.of();
        }
        AgentProperties.Rag rag = properties.getRag();
        FilterExpressionBuilder filters = new FilterExpressionBuilder();
        var versionFilter = filters.and(
            filters.eq("document_key", RESOURCE_NAME.replace(".md", "")),
            filters.eq("document_version", version)).build();
        return vectorStore.similaritySearch(SearchRequest.builder()
                .query(question)
                .topK(rag.getTopK())
                .similarityThreshold(rag.getSimilarityThreshold())
                .filterExpression(versionFilter)
                .build())
            .stream()
            .filter(document -> Objects.equals(RESOURCE_NAME.replace(".md", ""), String.valueOf(document.getMetadata().get("document_key"))))
            .filter(document -> Objects.equals(version, String.valueOf(document.getMetadata().get("document_version"))))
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
        KnowledgeIndexStatus restored = readRuntimeStatus();
        if (restored != null) status = restored;
        return status;
    }

    @Override
    public KnowledgeCurrentContent getCurrentContent() {
        if (documentMapper == null || versionMapper == null) {
            throw new ServiceException("知识库数据库不可用");
        }
        AgentKnowledgeDocument document = findConfiguredDocument();
        if (document == null || document.getPublishedVersionId() == null) {
            throw new ServiceException("当前知识库尚未发布稳定版本");
        }
        AgentKnowledgeVersion version = versionMapper.selectById(document.getPublishedVersionId());
        if (version == null || !StringUtils.hasText(version.getContent())) {
            throw new ServiceException("当前稳定知识库版本不存在或正文为空");
        }
        KnowledgeIndexStatus runtime = getStatus();
        // 灰度候选版本不改变稳定版本。本接口只允许读取 Redis 活动指针确认过的稳定版本，
        // 防止数据库已发布但应用尚未完成切换时把未实际生效的内容误报为线上内容。
        if (!runtime.active() || !runtime.manifestValid()
            || !Objects.equals(version.getId(), runtime.versionId())
            || !Objects.equals(version.getContentHash(), runtime.activeVersion())) {
            throw new ServiceException("当前稳定知识库索引未就绪");
        }
        return new KnowledgeCurrentContent(document.getId(), document.getDocumentKey(), version.getId(), version.getVersionNo(),
            version.getContentHash(), version.getContentLength(), version.getIndexStatus(), runtime.active(),
            runtime.rolloutPercent(), version.getContent());
    }

    @Override
    public synchronized void indexVersion(AgentKnowledgeVersion version) {
        indexVersionWithFailureMark(version, false);
    }

    /**
     * 任意入口的建索引失败都必须回写版本状态。这样启动自动入库失败后，后台无需依赖控制台日志
     * 也能识别失败版本；已存在的活动指针不会在这里被清除。
     */
    private void indexVersionWithFailureMark(AgentKnowledgeVersion version, boolean force) {
        try {
            indexVersionInternal(version, force);
        } catch (RuntimeException exception) {
            markIndexFailed(version, exception);
            throw exception;
        }
    }

    private synchronized void indexVersionInternal(AgentKnowledgeVersion version, boolean force) {
        if (version == null || !StringUtils.hasText(version.getContent())) throw new IllegalStateException("知识库版本内容为空");
        String lifecycleStatus = version.getStatus();
        String hash = version.getContentHash();
        if (!StringUtils.hasText(hash)) hash = sha256(version.getContent());
        String documentKey = RESOURCE_NAME.replace(".md", "");
        PreparedIndexData prepared = prepare(version.getContent(), RESOURCE_NAME, version.getDocumentId(), version.getId(), hash);
        String manifestKey = manifestKey(documentKey, version.getId(), hash);
        KnowledgeIndexManifest manifest = getManifest(manifestKey);
        if (force || manifestMismatch(manifest, documentKey, version.getDocumentId(), version.getId(), hash, prepared.documents()) != null) {
            indexInBatches(prepared.documents(), prepared.batchSize());
            manifest = new KnowledgeIndexManifest(documentKey, version.getDocumentId(), version.getId(), hash,
                prepared.documents().size(), Instant.now(),
                prepared.documents().stream().map(Document::getId).toList());
            redisCache.setCacheObject(manifestKey, manifest);
            // RedisTemplate 使用通用序列化器。写后立即回读能在启动阶段发现类型丢失、字段缺失
            // 或历史缓存残留，避免仅因数据库已标记 indexed 就把不可检索版本切为活动版本。
            manifest = getManifest(manifestKey, true);
        }
        String mismatch = manifestMismatch(manifest, documentKey, version.getDocumentId(), version.getId(), hash, prepared.documents());
        if (mismatch != null) {
            throw new IllegalStateException("知识库索引清单校验失败：versionId=" + version.getId()
                + "，manifestKey=" + manifestKey + "，原因=" + mismatch);
        }
        version.setContentHash(hash);
        version.setChunkCount(prepared.documents().size());
        version.setIndexStatus("indexed");
        if (!"published".equals(lifecycleStatus) && !"canary".equals(lifecycleStatus)) version.setStatus("indexed");
        version.setIndexName(VECTOR_INDEX_NAME);
        version.setIndexPrefix(VECTOR_PREFIX);
        version.setIndexedAt(java.time.LocalDateTime.now());
        version.setErrorMessage(null);
        if (versionMapper != null) versionMapper.updateById(version);
        status = new KnowledgeIndexStatus(true, hash, prepared.documents().size(), Instant.now(), hash, 0, "indexed",
            version.getId(), true, false);
    }

    @Override
    public void activateVersion(AgentKnowledgeDocument document, AgentKnowledgeVersion version, int rolloutPercent) {
        if (version == null) throw new IllegalStateException("知识库版本不存在");
        String manifestError = manifestValidationError(version);
        if (manifestError != null) throw new IllegalStateException("知识库版本索引不完整：" + manifestError);
        String stable = version.getContentHash();
        Long stableId = version.getId();
        if (document.getPublishedVersionId() != null && !Objects.equals(document.getPublishedVersionId(), version.getId()) && versionMapper != null) {
            AgentKnowledgeVersion stableVersion = versionMapper.selectById(document.getPublishedVersionId());
            String stableManifestError = manifestValidationError(stableVersion);
            if (stableManifestError != null) throw new IllegalStateException("当前稳定版本索引不完整：" + stableManifestError);
            stable = stableVersion.getContentHash();
            stableId = stableVersion.getId();
        }
        // 100% 发布后候选版本成为稳定版本；灰度期间稳定版本始终保持不变。
        if (rolloutPercent >= 100) {
            stable = version.getContentHash();
            stableId = version.getId();
        }
        Map<String, Object> active = new HashMap<>();
        active.put("stableVersion", stable);
        active.put("stableVersionId", stableId);
        boolean hasCandidate = rolloutPercent > 0 && rolloutPercent < 100;
        active.put("candidateVersion", hasCandidate ? version.getContentHash() : "");
        if (hasCandidate) active.put("candidateVersionId", version.getId());
        active.put("rolloutPercent", rolloutPercent);
        String documentKey = StringUtils.hasText(document.getDocumentKey()) ? document.getDocumentKey() : RESOURCE_NAME.replace(".md", "");
        redisCache.setCacheObject(ACTIVE_KEY + ":" + documentKey, active);
        status = new KnowledgeIndexStatus(true, stable, version.getChunkCount() == null ? 0 : version.getChunkCount(), Instant.now(),
            version.getContentHash(), rolloutPercent, version.getIndexStatus(), version.getId(), true, true);
    }

    @Override
    public void deactivateVersion(AgentKnowledgeDocument document) {
        String documentKey = StringUtils.hasText(document.getDocumentKey()) ? document.getDocumentKey() : RESOURCE_NAME.replace(".md", "");
        redisCache.deleteObject(ACTIVE_KEY + ":" + documentKey);
        status = KnowledgeIndexStatus.notIndexed();
    }

    private AgentKnowledgeVersion requirePublishedVersion() {
        if (documentMapper == null || versionMapper == null) throw new IllegalStateException("knowledge database unavailable");
        AgentKnowledgeDocument document = findConfiguredDocument();
        if (document == null || document.getPublishedVersionId() == null) throw new IllegalStateException("当前知识库尚未启用可检索版本");
        AgentKnowledgeVersion version = versionMapper.selectById(document.getPublishedVersionId());
        if (version == null) throw new IllegalStateException("当前发布版本不存在");
        return version;
    }

    private AgentKnowledgeDocument findConfiguredDocument() {
        return documentMapper.selectOne(new LambdaQueryWrapper<AgentKnowledgeDocument>()
            .eq(AgentKnowledgeDocument::getDocumentKey, RESOURCE_NAME.replace(".md", ""))
            .last("LIMIT 1"));
    }

    private PreparedIndexData prepare(String markdown, String resourceName, Long documentId, Long versionId, String version) {
        AgentProperties.Rag rag = properties.getRag();
        List<KnowledgeChunk> chunks = AgentKnowledgeDocumentSplitter.split(
            markdown,
            resourceName,
            version,
            rag.getChunkSize(),
            rag.getChunkOverlap());
        List<Document> documents = chunks.stream()
            .map(chunk -> {
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("source", resourceName);
                metadata.put("title", chunk.title());
                metadata.put("document_key", resourceName.replace(".md", ""));
                metadata.put("document_version", version);
                if (documentId != null) metadata.put("document_id", documentId);
                if (versionId != null) metadata.put("version_id", versionId);
                return new Document(chunk.id(), chunk.content(), metadata);
            })
            .toList();
        return new PreparedIndexData(version, documents, rag.getEmbeddingBatchSize());
    }

    private String manifestKey(String documentKey, Long versionId, String version) {
        return INDEX_MANIFEST_KEY + ":" + documentKey + ":" + (versionId == null ? "classpath" : versionId) + ":" + version;
    }

    private String manifestMismatch(KnowledgeIndexManifest manifest, String documentKey, Long documentId, Long versionId,
                                    String version, List<Document> documents) {
        if (manifest == null) return "Redis 中不存在索引清单";
        if (!Objects.equals(documentKey, manifest.getDocumentKey())) return "documentKey 不匹配";
        if (!Objects.equals(documentId, manifest.getDocumentId())) return "documentId 不匹配";
        if (!Objects.equals(versionId, manifest.getVersionId())) return "versionId 不匹配";
        if (!Objects.equals(version, manifest.documentVersion())) return "内容摘要不匹配";
        if (manifest.documentCount() != documents.size()) return "切片数量不匹配";
        if (!Objects.equals(manifest.documentIds(), documents.stream().map(Document::getId).toList())) return "切片 ID 不匹配";
        return null;
    }

    private boolean isManifestValid(AgentKnowledgeVersion version) {
        return manifestValidationError(version) == null;
    }

    private String manifestValidationError(AgentKnowledgeVersion version) {
        if (version == null) return "版本不存在";
        if (!StringUtils.hasText(version.getContentHash())) return "内容摘要为空";
        if (!StringUtils.hasText(version.getContent())) return "正文为空";
        PreparedIndexData prepared = prepare(version.getContent(), RESOURCE_NAME, version.getDocumentId(), version.getId(), version.getContentHash());
        String key = manifestKey(RESOURCE_NAME.replace(".md", ""), version.getId(), version.getContentHash());
        String mismatch = manifestMismatch(getManifest(key), RESOURCE_NAME.replace(".md", ""), version.getDocumentId(), version.getId(), version.getContentHash(), prepared.documents());
        return mismatch == null ? null : "versionId=" + version.getId() + "，manifestKey=" + key + "，原因=" + mismatch;
    }

    private KnowledgeIndexManifest getManifest(String key) {
        return getManifest(key, false);
    }

    /**
     * 启动时读到历史错误类型的清单可按“缺失”处理并触发重建；新写入后则必须严格回读，
     * 否则说明当前 Redis 序列化链路不可用，不能把该版本继续标记为已索引。
     */
    private KnowledgeIndexManifest getManifest(String key, boolean failOnUnexpectedType) {
        Object cached = redisCache.getCacheObject(key);
        if (cached == null) return null;
        if (cached instanceof KnowledgeIndexManifest manifest) return manifest;
        if (!failOnUnexpectedType) return null;
        throw new IllegalStateException("知识库索引清单类型错误：manifestKey=" + key + "，实际类型=" + cached.getClass().getName());
    }

    private void markIndexFailed(AgentKnowledgeVersion version, RuntimeException exception) {
        if (version == null) return;
        version.setIndexStatus("failed");
        // 已发布或灰度中的版本仍可能是 Redis 活动指针所指向的稳定版本；索引重建失败时只标记
        // 索引状态，不能擅自改变其发布生命周期，避免后台误判为已下线并破坏既有回滚口径。
        if (!"published".equals(version.getStatus()) && !"canary".equals(version.getStatus())) {
            version.setStatus("failed");
        }
        String message = exception.getMessage();
        version.setErrorMessage(StringUtils.hasText(message) ? message.substring(0, Math.min(message.length(), 2000)) : "知识库索引失败");
        if (versionMapper != null) versionMapper.updateById(version);
    }

    @SuppressWarnings("unchecked")
    private KnowledgeIndexStatus readRuntimeStatus() {
        try {
            Map<String, Object> active = redisCache.getCacheObject(ACTIVE_KEY + ":" + RESOURCE_NAME.replace(".md", ""));
            if (active == null || !StringUtils.hasText(String.valueOf(active.get("stableVersion")))) return null;
            String stable = String.valueOf(active.get("stableVersion"));
            Long stableId = toLong(active.get("stableVersionId"));
            KnowledgeIndexManifest manifest = getManifest(manifestKey(RESOURCE_NAME.replace(".md", ""), stableId, stable));
            boolean valid = manifest != null && Objects.equals(stable, manifest.documentVersion());
            return new KnowledgeIndexStatus(valid, stable, manifest == null ? 0 : manifest.documentCount(),
                manifest == null ? null : manifest.indexedAt(), stable,
                Integer.parseInt(String.valueOf(active.getOrDefault("rolloutPercent", 0))),
                valid ? "indexed" : "failed", stableId, valid, valid);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.longValue();
        try { return Long.valueOf(String.valueOf(value)); } catch (NumberFormatException ignored) { return null; }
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
