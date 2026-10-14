package com.ruoyi.ai.entity.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 知识库向量保留策略的只读预览，不包含 Redis 内容正文。 */
public record KnowledgeVectorRetentionPreview(boolean cleanupEnabled, int keepPublishedVersions,
                                              int minimumSupersededAgeDays, LocalDateTime eligibleBefore,
                                              Map<String, Long> redisNamespaceCounts,
                                              List<Candidate> candidates) {

    /** 同一内容摘要的版本共享切片 ID，因此以内容组为单位预览和清理。 */
    public record Candidate(String documentKey, String contentHash, String indexName, String indexPrefix,
                            List<Long> versionIds, List<Integer> versionNumbers,
                            LocalDateTime oldestReleaseEnd, int vectorCount) {
    }
}
