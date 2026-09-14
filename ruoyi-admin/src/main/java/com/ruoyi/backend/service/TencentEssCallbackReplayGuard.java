package com.ruoyi.backend.service;

import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 腾讯电子签回调的短期重放保护。
 *
 * <p>只保存原始报文的 SHA-256 摘要，不把合同、手机号或证件信息写入 Redis。占位必须发生在验签之后，
 * 防止匿名请求用无效报文填满缓存；业务处理失败时按令牌释放，允许供应商正常重试。</p>
 */
@Service
public class TencentEssCallbackReplayGuard {
    private static final String LOCK_KEY_PREFIX = "contract:tencent-ess:callback:lock:";
    private static final String COMPLETED_KEY_PREFIX = "contract:tencent-ess:callback:completed:";
    private static final long PROCESSING_LOCK_SECONDS = 120;

    private final RedisCache redisCache;
    private final TencentEssProperties properties;

    public TencentEssCallbackReplayGuard(RedisCache redisCache, TencentEssProperties properties) {
        this.redisCache = redisCache;
        this.properties = properties;
    }

    public ReplayClaim tryClaim(String rawBody) {
        return tryClaim(rawBody, null);
    }

    /** MsgId 是腾讯回调的稳定消息标识；没有 MsgId 时才退回原始报文摘要。 */
    public ReplayClaim tryClaim(String rawBody, String messageId) {
        if (rawBody == null || rawBody.isBlank()) {
            throw new ServiceException("腾讯电子签回调请求体不能为空");
        }
        String digest = messageId == null || messageId.isBlank()
            ? sha256(rawBody) : "msgid-" + sha256(messageId.trim());
        String completedKey = COMPLETED_KEY_PREFIX + digest;
        if (Boolean.TRUE.equals(redisCache.hasKey(completedKey))) {
            return null;
        }
        String lockKey = LOCK_KEY_PREFIX + digest;
        String token = UUID.randomUUID().toString();
        if (!redisCache.setCacheObjectIfAbsent(
            lockKey, token, PROCESSING_LOCK_SECONDS, TimeUnit.SECONDS)) {
            throw new ServiceException("相同的腾讯电子签回调正在处理中，请稍后重试");
        }
        /* 首次检查与抢锁之间可能已有请求完成，拿到锁后必须复查完成标记。 */
        if (Boolean.TRUE.equals(redisCache.hasKey(completedKey))) {
            redisCache.deleteObjectIfValueMatches(lockKey, token);
            return null;
        }
        return new ReplayClaim(lockKey, completedKey, token);
    }

    public void complete(ReplayClaim claim) {
        if (claim == null) {
            return;
        }
        redisCache.setCacheObject(claim.completedKey(), Boolean.TRUE,
            Math.toIntExact(normalizeTtlSeconds()), TimeUnit.SECONDS);
        redisCache.deleteObjectIfValueMatches(claim.lockKey(), claim.token());
    }

    public void release(ReplayClaim claim) {
        if (claim != null) {
            redisCache.deleteObjectIfValueMatches(claim.lockKey(), claim.token());
        }
    }

    private String sha256(String rawBody) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new ServiceException("无法生成腾讯电子签回调幂等摘要");
        }
    }

    private long normalizeTtlSeconds() {
        Integer configured = properties.getCallbackReplayTtlSeconds();
        int value = configured == null ? 604800 : configured;
        return Math.max(300, Math.min(value, 2592000));
    }

    public record ReplayClaim(String lockKey, String completedKey, String token) {
    }
}
