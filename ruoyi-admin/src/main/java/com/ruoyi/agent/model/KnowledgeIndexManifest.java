package com.ruoyi.agent.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 持久化到 Redis 的知识索引清单。
 */
public record KnowledgeIndexManifest(String documentVersion,
                                     int documentCount,
                                     Instant indexedAt,
                                     List<String> documentIds) implements Serializable {
}
