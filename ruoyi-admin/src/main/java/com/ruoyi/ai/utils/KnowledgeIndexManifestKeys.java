package com.ruoyi.ai.utils;

import com.ruoyi.ai.config.AgentProperties;

/** 集中生成与向量空间隔离的知识索引清单键。 */
public final class KnowledgeIndexManifestKeys {

    private static final String PREFIX = "agent:knowledge:index-manifest";

    private KnowledgeIndexManifestKeys() {
    }

    public static String key(AgentProperties properties, String documentKey, Long versionId, String contentHash) {
        String vectorSpace = properties.getRag().getVectorIndexName() + ":" + properties.getRag().getEmbeddingModelId();
        return PREFIX + ":" + vectorSpace + ":" + documentKey + ":"
            + (versionId == null ? "classpath" : versionId) + ":" + contentHash;
    }
}
