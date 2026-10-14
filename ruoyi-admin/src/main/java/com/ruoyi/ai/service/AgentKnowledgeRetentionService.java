package com.ruoyi.ai.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.ai.config.AgentProperties;
import com.ruoyi.ai.entity.domain.KnowledgeChunk;
import com.ruoyi.ai.entity.domain.KnowledgeIndexManifest;
import com.ruoyi.ai.entity.domain.KnowledgeVectorRetentionPreview;
import com.ruoyi.ai.entity.po.AgentKnowledgeDocument;
import com.ruoyi.ai.entity.po.AgentKnowledgeOperationLog;
import com.ruoyi.ai.entity.po.AgentKnowledgeRelease;
import com.ruoyi.ai.entity.po.AgentKnowledgeVersion;
import com.ruoyi.ai.mapper.AgentKnowledgeDocumentMapper;
import com.ruoyi.ai.mapper.AgentKnowledgeOperationLogMapper;
import com.ruoyi.ai.mapper.AgentKnowledgeReleaseMapper;
import com.ruoyi.ai.mapper.AgentKnowledgeVersionMapper;
import com.ruoyi.ai.utils.AgentKnowledgeDocumentSplitter;
import com.ruoyi.ai.utils.AgentKnowledgeLifecycleLock;
import com.ruoyi.ai.utils.AgentKnowledgeVectorStoreSupport;
import com.ruoyi.ai.utils.KnowledgeIndexManifestKeys;
import com.ruoyi.common.core.redis.RedisCache;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/** 已发布知识版本向量的保留预览和幂等清理。 */
@Slf4j
@Service
public class AgentKnowledgeRetentionService {

    private static final String DOCUMENT_KEY = "customer-service-business-knowledge";
    private static final Set<String> RETIRED_RELEASE_STATUSES = Set.of("superseded", "rolled_back");
    private static final Set<String> RETRYABLE_INDEX_STATUSES = Set.of("indexed", "cleaning", "cleanup_failed");

    private final AgentKnowledgeDocumentMapper documentMapper;
    private final AgentKnowledgeVersionMapper versionMapper;
    private final AgentKnowledgeReleaseMapper releaseMapper;
    private final AgentKnowledgeOperationLogMapper operationLogMapper;
    private final RedisCache redisCache;
    private final VectorStore vectorStore;
    private final AgentProperties properties;
    private final AgentKnowledgeLifecycleLock lifecycleLock;
    private final AgentKnowledgeVectorStoreSupport vectorStoreSupport;

    public AgentKnowledgeRetentionService(AgentKnowledgeDocumentMapper documentMapper,
                                         AgentKnowledgeVersionMapper versionMapper,
                                         AgentKnowledgeReleaseMapper releaseMapper,
                                         AgentKnowledgeOperationLogMapper operationLogMapper,
                                         RedisCache redisCache, VectorStore vectorStore,
                                         AgentProperties properties, AgentKnowledgeLifecycleLock lifecycleLock,
                                         AgentKnowledgeVectorStoreSupport vectorStoreSupport) {
        this.documentMapper = documentMapper;
        this.versionMapper = versionMapper;
        this.releaseMapper = releaseMapper;
        this.operationLogMapper = operationLogMapper;
        this.redisCache = redisCache;
        this.vectorStore = vectorStore;
        this.properties = properties;
        this.lifecycleLock = lifecycleLock;
        this.vectorStoreSupport = vectorStoreSupport;
    }

    /** 只读返回过期候选和 Redis 命名空间计数；不触发删除或状态更新。 */
    public KnowledgeVectorRetentionPreview preview() {
        AgentProperties.Rag.Retention retention = properties.getRag().getRetention();
        LocalDateTime eligibleBefore = LocalDateTime.now().minusDays(Math.max(0, retention.getMinimumSupersededAgeDays()));
        List<KnowledgeVectorRetentionPreview.Candidate> candidates = new ArrayList<>();
        List<AgentKnowledgeDocument> documents = documentMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeDocument>()
            .eq(AgentKnowledgeDocument::getDocumentKey, DOCUMENT_KEY));
        for (AgentKnowledgeDocument document : documents) {
            candidates.addAll(findEligibleGroups(document, eligibleBefore, retention.getKeepPublishedVersions()).stream()
                .map(group -> toPreviewCandidate(document, group))
                .filter(Objects::nonNull)
                .toList());
        }
        candidates.sort(Comparator.comparing(KnowledgeVectorRetentionPreview.Candidate::oldestReleaseEnd,
            Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(KnowledgeVectorRetentionPreview.Candidate::contentHash));
        return new KnowledgeVectorRetentionPreview(retention.isCleanupEnabled(),
            Math.max(1, retention.getKeepPublishedVersions()), Math.max(0, retention.getMinimumSupersededAgeDays()),
            eligibleBefore, vectorStoreSupport.countKnownNamespaces(), List.copyOf(candidates));
    }

    /** 被定时任务调用。关闭配置时不写 Redis、不修改数据库。 */
    public CleanupSummary cleanupExpiredVectors() {
        AgentProperties.Rag.Retention retention = properties.getRag().getRetention();
        if (!retention.isCleanupEnabled()) return new CleanupSummary(0, 0, 0);

        AtomicInteger groupsCleaned = new AtomicInteger();
        AtomicInteger vectorsDeleted = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();
        LocalDateTime eligibleBefore = LocalDateTime.now().minusDays(Math.max(0, retention.getMinimumSupersededAgeDays()));
        List<AgentKnowledgeDocument> documents = documentMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeDocument>()
            .eq(AgentKnowledgeDocument::getDocumentKey, DOCUMENT_KEY));
        for (AgentKnowledgeDocument document : documents) {
            AgentKnowledgeLifecycleLock.LockHandle lock = lifecycleLock.tryAcquireDocument(document.getId());
            if (lock == null) {
                log.info("知识库向量清理跳过忙碌文档 documentId={}", document.getId());
                continue;
            }
            try (lock) {
                // 获取锁后重算保护集合，避免使用预览时已过期的发布状态作删除依据。
                List<CleanupGroup> groups = findEligibleGroups(document, eligibleBefore,
                    retention.getKeepPublishedVersions());
                for (CleanupGroup group : groups) {
                    try {
                        int deleted = cleanupGroup(document, group, retention.getCleanupBatchSize());
                        groupsCleaned.incrementAndGet();
                        vectorsDeleted.addAndGet(deleted);
                    } catch (RuntimeException exception) {
                        failures.incrementAndGet();
                        log.error("知识库历史向量清理失败 documentId={} versionIds={} reason={}",
                            document.getId(), group.versions().stream().map(AgentKnowledgeVersion::getId).toList(),
                            exception.getMessage(), exception);
                    }
                }
            }
        }
        return new CleanupSummary(groupsCleaned.get(), vectorsDeleted.get(), failures.get());
    }

    private List<CleanupGroup> findEligibleGroups(AgentKnowledgeDocument document, LocalDateTime eligibleBefore,
                                                   int keepPublishedVersions) {
        List<AgentKnowledgeVersion> versions = versionMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeVersion>()
            .eq(AgentKnowledgeVersion::getDocumentId, document.getId()));
        List<AgentKnowledgeRelease> releases = releaseMapper.selectList(new LambdaQueryWrapper<AgentKnowledgeRelease>()
            .eq(AgentKnowledgeRelease::getDocumentId, document.getId()));
        Set<Long> protectedVersionIds = protectedVersionIds(document, releases, keepPublishedVersions);
        Map<Long, LocalDateTime> retiredAt = retiredReleaseEndTimes(releases);
        Map<VectorSpaceKey, List<AgentKnowledgeVersion>> versionGroups = versions.stream()
            .filter(version -> RETRYABLE_INDEX_STATUSES.contains(version.getIndexStatus()))
            .filter(this::usesCurrentVectorSpace)
            .filter(version -> StringUtils.hasText(version.getContentHash()))
            .collect(Collectors.groupingBy(version -> new VectorSpaceKey(version.getIndexName(), version.getIndexPrefix(),
                version.getContentHash()), LinkedHashMap::new, Collectors.toList()));

        List<CleanupGroup> eligible = new ArrayList<>();
        for (Map.Entry<VectorSpaceKey, List<AgentKnowledgeVersion>> entry : versionGroups.entrySet()) {
            List<AgentKnowledgeVersion> groupVersions = entry.getValue();
            boolean allVersionsRetiredAndEligible = groupVersions.stream().allMatch(version -> {
                LocalDateTime endTime = retiredAt.get(version.getId());
                return !protectedVersionIds.contains(version.getId()) && endTime != null && !endTime.isAfter(eligibleBefore);
            });
            if (!allVersionsRetiredAndEligible) continue;

            boolean manifestsComplete = true;
            List<String> recoveredIds = new ArrayList<>();
            for (AgentKnowledgeVersion version : groupVersions) {
                KnowledgeIndexManifest manifest = readManifest(document, version);
                List<String> expectedIds = expectedDocumentIds(version);
                boolean cleanupWasStarted = "cleaning".equals(version.getIndexStatus())
                    || "cleanup_failed".equals(version.getIndexStatus());
                if (manifest == null && cleanupWasStarted
                    && vectorStoreSupport.allDocumentsAbsent(version.getIndexPrefix(), expectedIds)) {
                    recoveredIds.addAll(expectedIds);
                    continue;
                }
                if (!manifestMatches(version, manifest, expectedIds)) {
                    manifestsComplete = false;
                    break;
                }
                recoveredIds.addAll(manifest.documentIds());
            }
            if (!manifestsComplete || recoveredIds.isEmpty()) continue;

            List<String> ids = recoveredIds.stream().distinct().toList();
            LocalDateTime oldestReleaseEnd = groupVersions.stream().map(version -> retiredAt.get(version.getId()))
                .filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
            if (oldestReleaseEnd == null) continue;
            eligible.add(new CleanupGroup(entry.getKey(), List.copyOf(groupVersions), ids,
                oldestReleaseEnd));
        }
        return eligible;
    }

    private Set<Long> protectedVersionIds(AgentKnowledgeDocument document, List<AgentKnowledgeRelease> releases,
                                          int keepPublishedVersions) {
        Set<Long> protectedIds = new HashSet<>();
        if (document.getPublishedVersionId() != null) protectedIds.add(document.getPublishedVersionId());
        releases.stream().filter(release -> "published".equals(release.getStatus()))
            .map(AgentKnowledgeRelease::getVersionId).filter(Objects::nonNull).forEach(protectedIds::add);

        int keepCount = Math.max(1, keepPublishedVersions);
        Set<Long> recentIds = new HashSet<>();
        releases.stream().filter(release -> release.getVersionId() != null)
            .sorted(Comparator.comparing(AgentKnowledgeRelease::getReleasedAt,
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(AgentKnowledgeRelease::getId,
                Comparator.nullsLast(Comparator.reverseOrder())))
            .map(AgentKnowledgeRelease::getVersionId)
            .filter(recentIds::add)
            .limit(keepCount)
            .forEach(protectedIds::add);
        return protectedIds;
    }

    private Map<Long, LocalDateTime> retiredReleaseEndTimes(List<AgentKnowledgeRelease> releases) {
        Map<Long, LocalDateTime> retiredAt = new HashMap<>();
        for (AgentKnowledgeRelease release : releases) {
            if (release.getVersionId() == null || !RETIRED_RELEASE_STATUSES.contains(release.getStatus())
                || release.getEndsAt() == null) continue;
            retiredAt.merge(release.getVersionId(), release.getEndsAt(),
                (left, right) -> left.isAfter(right) ? left : right);
        }
        return retiredAt;
    }

    private boolean usesCurrentVectorSpace(AgentKnowledgeVersion version) {
        return Objects.equals(properties.getRag().getVectorIndexName(), version.getIndexName())
            && Objects.equals(properties.getRag().getVectorPrefix(), version.getIndexPrefix());
    }

    private KnowledgeVectorRetentionPreview.Candidate toPreviewCandidate(AgentKnowledgeDocument document,
                                                                           CleanupGroup group) {
        return new KnowledgeVectorRetentionPreview.Candidate(document.getDocumentKey(), group.key().contentHash(),
            group.key().indexName(), group.key().indexPrefix(),
            group.versions().stream().map(AgentKnowledgeVersion::getId).toList(),
            group.versions().stream().map(AgentKnowledgeVersion::getVersionNo).toList(),
            group.oldestReleaseEnd(), group.documentIds().size());
    }

    private int cleanupGroup(AgentKnowledgeDocument document, CleanupGroup group, int configuredBatchSize) {
        int batchSize = Math.max(1, configuredBatchSize);
        Map<Long, String> originalStatuses = group.versions().stream().collect(Collectors.toMap(
            AgentKnowledgeVersion::getId, AgentKnowledgeVersion::getIndexStatus));
        try {
            for (AgentKnowledgeVersion version : group.versions()) {
                if (!"cleaning".equals(version.getIndexStatus())) {
                    version.setIndexStatus("cleaning");
                    updateRequired(version, "无法登记向量清理状态");
                }
            }
            for (int start = 0; start < group.documentIds().size(); start += batchSize) {
                int end = Math.min(start + batchSize, group.documentIds().size());
                vectorStore.delete(group.documentIds().subList(start, end));
            }
            if (!vectorStoreSupport.allDocumentsAbsent(group.key().indexPrefix(), group.documentIds())) {
                throw new IllegalStateException("Redis 仍存在未能删除的向量切片");
            }

            // 清单仅在确认所有向量 key 已删除后移除；异常中断时可依清单幂等重试。
            List<String> manifestKeys = group.versions().stream().map(version -> manifestKey(document, version)).toList();
            redisCache.deleteObject(manifestKeys);
            for (String manifestKey : manifestKeys) {
                if (redisCache.getCacheObject(manifestKey) != null) {
                    throw new IllegalStateException("Redis 知识索引清单删除后仍可读取");
                }
            }

            LocalDateTime cleanedAt = LocalDateTime.now();
            for (AgentKnowledgeVersion version : group.versions()) {
                version.setIndexStatus("cleaned");
                version.setChunkCount(0);
                version.setVectorCleanedAt(cleanedAt);
                version.setErrorMessage(null);
                updateRequired(version, "向量删除后无法保存完成状态");
                audit(document, version, "success", originalStatuses.get(version.getId()),
                    "cleaned:" + group.documentIds().size());
            }
            return group.documentIds().size();
        } catch (RuntimeException exception) {
            for (AgentKnowledgeVersion version : group.versions()) {
                version.setIndexStatus("cleanup_failed");
                version.setErrorMessage(limit(exception.getMessage(), 2000));
                versionMapper.updateById(version);
                audit(document, version, "failed", originalStatuses.get(version.getId()), limit(exception.getMessage(), 1000));
            }
            throw exception;
        }
    }

    private KnowledgeIndexManifest readManifest(AgentKnowledgeDocument document, AgentKnowledgeVersion version) {
        String key = manifestKey(document, version);
        Object value = redisCache.getCacheObject(key);
        return value instanceof KnowledgeIndexManifest manifest ? manifest : null;
    }

    private boolean manifestMatches(AgentKnowledgeVersion version, KnowledgeIndexManifest manifest,
                                    List<String> expectedIds) {
        if (manifest == null || !Objects.equals(DOCUMENT_KEY, manifest.getDocumentKey())
            || !Objects.equals(version.getDocumentId(), manifest.getDocumentId())
            || !Objects.equals(version.getId(), manifest.getVersionId())
            || !Objects.equals(version.getContentHash(), manifest.documentVersion())
            || manifest.documentIds() == null || manifest.documentIds().isEmpty()) return false;
        return manifest.documentCount() == expectedIds.size() && expectedIds.equals(manifest.documentIds());
    }

    private List<String> expectedDocumentIds(AgentKnowledgeVersion version) {
        return AgentKnowledgeDocumentSplitter.split(version.getContent(),
                "customer-service-business-knowledge.md", version.getContentHash(), properties.getRag().getChunkSize(),
                properties.getRag().getChunkOverlap()).stream()
            .map(KnowledgeChunk::id).toList();
    }

    private String manifestKey(AgentKnowledgeDocument document, AgentKnowledgeVersion version) {
        return KnowledgeIndexManifestKeys.key(properties, document.getDocumentKey(), version.getId(), version.getContentHash());
    }

    private void audit(AgentKnowledgeDocument document, AgentKnowledgeVersion version, String result,
                       String before, String after) {
        try {
            AgentKnowledgeOperationLog logEntry = new AgentKnowledgeOperationLog();
            logEntry.setDocumentId(document.getId());
            logEntry.setVersionId(version.getId());
            logEntry.setOperationType("vector_cleanup");
            logEntry.setOperationResult(result);
            logEntry.setBeforeSummary(before);
            logEntry.setAfterSummary(after);
            logEntry.setErrorMessage("failed".equals(result) ? after : null);
            logEntry.setOperatorId(0L);
            logEntry.setOperatorName("system-retention");
            logEntry.setCreateBy("system-retention");
            logEntry.setUpdateBy("system-retention");
            operationLogMapper.insert(logEntry);
        } catch (RuntimeException exception) {
            // 审计写入失败不能把已经完成的 Redis 清理回滚成“未完成”，否则会重复报告状态。
            log.error("知识库向量清理审计写入失败 documentId={} versionId={} result={}",
                document.getId(), version.getId(), result, exception);
        }
    }

    private void updateRequired(AgentKnowledgeVersion version, String message) {
        if (versionMapper.updateById(version) < 1) throw new IllegalStateException(message + "：versionId=" + version.getId());
    }

    private String limit(String value, int maxLength) {
        if (!StringUtils.hasText(value)) return "向量清理失败";
        return value.substring(0, Math.min(value.length(), maxLength));
    }

    private record VectorSpaceKey(String indexName, String indexPrefix, String contentHash) {
    }

    private record CleanupGroup(VectorSpaceKey key, List<AgentKnowledgeVersion> versions,
                                List<String> documentIds,
                                LocalDateTime oldestReleaseEnd) {
    }

    public record CleanupSummary(int groupsCleaned, int vectorsDeleted, int failures) {
    }
}
