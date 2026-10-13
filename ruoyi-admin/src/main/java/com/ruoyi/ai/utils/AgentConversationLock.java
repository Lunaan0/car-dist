package com.ruoyi.ai.utils;

import com.ruoyi.common.exception.ServiceException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 同一会话的 Redis 分布式锁。
 *
 * <p>锁值使用随机令牌，释放时通过 Lua 脚本校验所有者，避免已超时的旧请求误删新请求持有的锁。</p>
 */
@Component
@SuppressWarnings({"rawtypes", "unchecked"})
public class AgentConversationLock {

    // SSE 无输出超时为 30 秒，MVC/App 请求最长 120 秒；180 秒 TTL 兜底进程异常退出后的残留锁。
    private static final long LOCK_TTL_SECONDS = 180;
    private static final int USER_LOCK_WAIT_ATTEMPTS = 12;
    private static final long USER_LOCK_WAIT_INTERVAL_MILLIS = 100L;
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
        Long.class);

    private final RedisTemplate redisTemplate;

    public AgentConversationLock(RedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 获取会话请求锁。锁已被占用时拒绝并发续聊，避免上下文和回答顺序错乱。
     */
    public LockHandle acquireConversation(String conversationId) {
        return acquire("agent:conversation-lock:" + conversationId, "当前会话正在回复，请等待本次回复结束后再发送消息");
    }

    /**
     * 同一用户每天只允许一条 AI 会话链路。以用户维度加锁可以同时保护“查找今日会话”和“首次创建”两个步骤，
     * 避免多设备并发首问时各自创建一条当天会话。
     */
    public LockHandle acquireUserConversation(Long userId) {
        String key = "agent:user-conversation-lock:" + userId;
        for (int attempt = 0; attempt < USER_LOCK_WAIT_ATTEMPTS; attempt++) {
            LockHandle handle = tryAcquire(key);
            if (handle != null) return handle;
            if (attempt + 1 < USER_LOCK_WAIT_ATTEMPTS) {
                try {
                    // 停止流或收到 complete 事件后，Servlet 取消/收尾回调会稍晚释放锁。
                    // 短暂等待可吸收这一竞态，不让紧随其后的合法提问误报“仍在回复”。
                    Thread.sleep(USER_LOCK_WAIT_INTERVAL_MILLIS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new ServiceException("等待上一条回复结束时被中断，请重试");
                }
            }
        }
        throw new ServiceException("当前会话正在回复，请等待本次回复结束后再发送消息");
    }

    /**
     * 尝试获取摘要任务锁。摘要可由下一轮补偿，因此遇到并发任务时直接跳过即可。
     */
    public LockHandle tryAcquireSummary(String conversationId) {
        return tryAcquire("agent:conversation-summary-lock:" + conversationId);
    }

    private LockHandle acquire(String key, String message) {
        LockHandle handle = tryAcquire(key);
        if (handle == null) {
            throw new ServiceException(message);
        }
        return handle;
    }

    private LockHandle tryAcquire(String key) {
        String token = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, token, LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(acquired) ? new LockHandle(key, token) : null;
    }

    /** 锁句柄只能由当前持有者释放。 */
    public final class LockHandle implements AutoCloseable {

        private final String key;
        private final String token;
        private boolean released;

        private LockHandle(String key, String token) {
            this.key = key;
            this.token = token;
        }

        @Override
        public synchronized void close() {
            if (released) {
                return;
            }
            redisTemplate.execute(RELEASE_SCRIPT, Collections.singletonList(key), token);
            released = true;
        }
    }
}
