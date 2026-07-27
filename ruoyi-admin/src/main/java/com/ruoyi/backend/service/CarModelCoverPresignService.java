package com.ruoyi.backend.service;

import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 车型封面图临时访问地址服务。
 *
 * <p>该服务属于车型领域：只处理 car-model 目录下的对象键，并缓存短期签名地址。
 * S3 签名能力仍由 ObjectStorageService 提供，业务层不直接依赖具体对象存储实现。</p>
 */
@Service
@RequiredArgsConstructor
public class CarModelCoverPresignService {

    private static final String CAR_MODEL_FOLDER = "car-model/";
    private static final String CACHE_KEY_PREFIX = "oss:car-model:cover:presign:";
    private static final long PRESIGNED_URL_SAFETY_SECONDS = 75L;

    private final ObjectStorageService objectStorageService;
    private final RedisCache redisCache;
    private final S3ObjectStorageProperties objectStorageProperties;

    public boolean supports(String objectKey) {
        return objectKey != null && objectKey.trim().startsWith(CAR_MODEL_FOLDER);
    }

    public String getPresignedUrl(String objectKey) {
        String normalizedObjectKey = objectKey.trim();
        String cacheKey = CACHE_KEY_PREFIX + normalizedObjectKey;
        String cachedUrl = redisCache.getCacheObject(cacheKey);
        if (cachedUrl != null && !cachedUrl.isBlank()) {
            return cachedUrl;
        }

        String presignedUrl = objectStorageService.createPresignedGetUrl(null, normalizedObjectKey);
        redisCache.setCacheObject(cacheKey, presignedUrl, resolveCacheSeconds(), TimeUnit.SECONDS);
        return presignedUrl;
    }

    private int resolveCacheSeconds() {
        long signedUrlExpireSeconds = Math.max(60L, objectStorageProperties.getPresignGetExpireSeconds());
        return (int) Math.max(1L, signedUrlExpireSeconds - PRESIGNED_URL_SAFETY_SECONDS);
    }
}
