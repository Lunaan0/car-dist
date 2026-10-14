package com.ruoyi.ai.utils;

import com.ruoyi.ai.config.AgentProperties;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.Pipeline;
import redis.clients.jedis.Response;
import redis.clients.jedis.params.ScanParams;
import redis.clients.jedis.resps.ScanResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Redis 向量记录的存在性检查与只读命名空间盘点。 */
@Component
public class AgentKnowledgeVectorStoreSupport {

    private static final String LEGACY_ROOT_PREFIX = "rag:document:";
    private static final String LEGACY_V2_PREFIX = "rag:document:v2:";
    private static final String LEGACY_V3_PREFIX = "rag:document:v3:";

    private final VectorStore vectorStore;
    private final AgentProperties properties;

    public AgentKnowledgeVectorStoreSupport(VectorStore vectorStore, AgentProperties properties) {
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    /**
     * 使用向量库自己的 Redis 客户端批量核对 Spring AI 实际使用的 JSON key。
     * 非 Redis VectorStore 没有 Jedis 原生客户端时沿用其自身的完整性保证；
     * 本项目默认 Redis VectorStore 会进入精确 key 检查。
     */
    public boolean allDocumentsExist(String prefix, List<String> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) return false;
        JedisPooled jedis = nativeJedis();
        if (jedis == null) return true;
        try (Pipeline pipeline = jedis.pipelined()) {
            List<Response<Boolean>> exists = new ArrayList<>(documentIds.size());
            for (String documentId : documentIds) {
                exists.add(pipeline.exists(prefix + documentId));
            }
            pipeline.sync();
            return exists.stream().allMatch(response -> Boolean.TRUE.equals(response.get()));
        }
    }

    /** 清理完成后验证向量 key 已全部消失；无法访问 Redis 原生客户端时按失败处理。 */
    public boolean allDocumentsAbsent(String prefix, List<String> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) return true;
        JedisPooled jedis = nativeJedis();
        if (jedis == null) return false;
        try (Pipeline pipeline = jedis.pipelined()) {
            List<Response<Boolean>> exists = new ArrayList<>(documentIds.size());
            for (String documentId : documentIds) {
                exists.add(pipeline.exists(prefix + documentId));
            }
            pipeline.sync();
            return exists.stream().noneMatch(response -> Boolean.TRUE.equals(response.get()));
        }
    }

    /**
     * 只读扫描已知知识库前缀，用于发布前人工确认旧命名空间范围；
     * 本方法不执行任何 Redis 删除。
     */
    public Map<String, Long> countKnownNamespaces() {
        JedisPooled jedis = nativeJedis();
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("active", 0L);
        counts.put("legacy-v2", 0L);
        counts.put("legacy-v3", 0L);
        counts.put("legacy-unversioned", 0L);
        if (jedis == null) return counts;

        String activePrefix = properties.getRag().getVectorPrefix();
        ScanParams params = new ScanParams().match(LEGACY_ROOT_PREFIX + "*").count(500);
        String cursor = ScanParams.SCAN_POINTER_START;
        do {
            ScanResult<String> result = jedis.scan(cursor, params);
            for (String key : result.getResult()) {
                if (key.startsWith(activePrefix)) {
                    counts.compute("active", (ignored, count) -> count + 1);
                } else if (key.startsWith(LEGACY_V2_PREFIX)) {
                    counts.compute("legacy-v2", (ignored, count) -> count + 1);
                } else if (key.startsWith(LEGACY_V3_PREFIX)) {
                    counts.compute("legacy-v3", (ignored, count) -> count + 1);
                } else if (key.startsWith(LEGACY_ROOT_PREFIX)) {
                    counts.compute("legacy-unversioned", (ignored, count) -> count + 1);
                }
            }
            cursor = result.getCursor();
        } while (!ScanParams.SCAN_POINTER_START.equals(cursor));
        return counts;
    }

    private JedisPooled nativeJedis() {
        Optional<?> nativeClient = vectorStore.getNativeClient();
        if (nativeClient == null || nativeClient.isEmpty()) return null;
        Object client = nativeClient.get();
        return client instanceof JedisPooled jedis ? jedis : null;
    }
}
