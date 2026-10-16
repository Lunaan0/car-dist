package com.ruoyi.ai.utils;

import com.ruoyi.common.exception.ServiceException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 发布、回滚和向量清理共用的知识库文档级分布式锁。 */
@Component
@SuppressWarnings({"rawtypes", "unchecked"})
public class AgentKnowledgeLifecycleLock {

    private static final long LOCK_TTL_SECONDS = 3600;
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
        Long.class);
    private static final DefaultRedisScript<Long> RENEW_SCRIPT = new DefaultRedisScript<>(
        // RedisTemplate 用 FastJSON 序列化脚本参数，TTL 会以 JSON 值传入；先解码成数字再交给 EXPIRE。
        "if redis.call('get', KEYS[1]) == ARGV[1] then " +
        "local ttl = tonumber(cjson.decode(ARGV[2])) " +
        "if not ttl or ttl <= 0 then return redis.error_reply('invalid lock ttl') end " +
        "return redis.call('expire', KEYS[1], ttl) else return 0 end",
        Long.class);

    private final RedisTemplate redisTemplate;
    private final boolean noOp;

    @Autowired
    public AgentKnowledgeLifecycleLock(RedisTemplate redisTemplate) {
        this(redisTemplate, false);
    }

    private AgentKnowledgeLifecycleLock(RedisTemplate redisTemplate, boolean noOp) {
        this.redisTemplate = redisTemplate;
        this.noOp = noOp;
    }

    /** 后台人工操作遇到同文档清理时明确失败，避免发布指针与向量删除交错。 */
    public LockHandle acquireDocument(Long documentId) {
        LockHandle handle = tryAcquireDocument(documentId);
        if (handle == null) throw new ServiceException("知识库正在发布、回滚或清理，请稍后重试");
        return handle;
    }

    /** 定时清理遇到已占用文档锁时跳过该文档，下次周期再处理。 */
    public LockHandle tryAcquireDocument(Long documentId) {
        if (noOp) return new LockHandle(null, null, true);
        String key = "agent:knowledge:lifecycle-lock:" + documentId;
        String token = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, token, LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(acquired) ? new LockHandle(key, token, false) : null;
    }

    /** 仅供保留旧单元测试构造方式使用；生产环境由 Spring 注入 Redis 锁。 */
    public static AgentKnowledgeLifecycleLock noOp() {
        return new AgentKnowledgeLifecycleLock(null, true);
    }

    public final class LockHandle implements AutoCloseable {
        private final String key;
        private final String token;
        private final boolean noOpHandle;
        private boolean released;

        private LockHandle(String key, String token, boolean noOpHandle) {
            this.key = key;
            this.token = token;
            this.noOpHandle = noOpHandle;
        }

        /** 长时间向量重建后，在切换线上指针前确认锁仍归当前请求持有。 */
        public void renewOrThrow() {
            if (noOpHandle) return;
            Long renewed = (Long) redisTemplate.execute(RENEW_SCRIPT, Collections.singletonList(key), token,
                String.valueOf(LOCK_TTL_SECONDS));
            if (!Long.valueOf(1L).equals(renewed)) {
                throw new ServiceException("知识库操作锁已失效，请重新执行操作");
            }
        }

        @Override
        public synchronized void close() {
            if (released || noOpHandle) {
                released = true;
                return;
            }
            redisTemplate.execute(RELEASE_SCRIPT, Collections.singletonList(key), token);
            released = true;
        }
    }
}
