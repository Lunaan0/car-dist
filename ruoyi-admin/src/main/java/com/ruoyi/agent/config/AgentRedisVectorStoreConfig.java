package com.ruoyi.agent.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.JedisPooled;

import static org.springframework.ai.vectorstore.redis.RedisVectorStore.MetadataField.numeric;
import static org.springframework.ai.vectorstore.redis.RedisVectorStore.MetadataField.tag;

/**
 * 创建仅供 RAG 使用的向量库客户端，不改变项目现有的 Lettuce 缓存客户端。
 *
 * <p>Spring AI 1.0 的 Redis 自动配置只识别 JedisConnectionFactory；项目原有缓存由 Lettuce
 * 管理，因此此处单独创建轻量 JedisPooled，避免令牌、验证码和业务缓存的连接方式被整体替换。</p>
 */
@Configuration
public class AgentRedisVectorStoreConfig {

    public static final String VECTOR_INDEX_NAME = "rag-knowledge-index-v2";
    public static final String VECTOR_PREFIX = "rag:document:v2:";

    @Bean
    @ConditionalOnMissingBean(VectorStore.class)
    public VectorStore agentVectorStore(EmbeddingModel embeddingModel, RedisProperties redisProperties) {
        DefaultJedisClientConfig.Builder clientConfig = DefaultJedisClientConfig.builder();
        // 空字符串代表未启用 Redis 认证；Jedis 若收到空密码仍会发送 AUTH，
        // 会使未启用认证的本地 Redis 启动失败，因此只有存在有效密码时才配置认证。
        if (StringUtils.hasText(redisProperties.getPassword())) {
            clientConfig.password(redisProperties.getPassword());
        }
        if (redisProperties.getTimeout() != null) {
            clientConfig.timeoutMillis((int) redisProperties.getTimeout().toMillis());
        }

        JedisPooled jedis = new JedisPooled(new HostAndPort(redisProperties.getHost(), redisProperties.getPort()),
            clientConfig.build());

        // 使用独立前缀隔离 RAG 哈希数据，避免与登录令牌、验证码等普通缓存键混用。
        return RedisVectorStore.builder(jedis, embeddingModel)
            .initializeSchema(true)
            // v2 使用独立索引，避免旧 schema 中不存在版本 metadata 字段时过滤失败。
            .indexName(VECTOR_INDEX_NAME)
            .prefix(VECTOR_PREFIX)
            .metadataFields(
                tag("document_key"),
                tag("document_version"),
                numeric("document_id"),
                numeric("version_id"))
            .build();
    }
}
