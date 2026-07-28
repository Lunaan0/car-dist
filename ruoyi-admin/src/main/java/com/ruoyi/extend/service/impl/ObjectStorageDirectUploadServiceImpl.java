package com.ruoyi.extend.service.impl;

import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.entity.dto.ObjectStoragePresignUploadRequest;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStoragePresignUploadVo;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadIntent;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.service.ObjectStorageDirectUploadService;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/** 前端直传申请与当前 App 用户绑定的业务实现。 */
@Service
@RequiredArgsConstructor
public class ObjectStorageDirectUploadServiceImpl implements ObjectStorageDirectUploadService {

    private static final String UPLOAD_INTENT_CACHE_PREFIX = "object-storage:upload-intent:";
    private static final String UPLOAD_RATE_LIMIT_CACHE_PREFIX = "object-storage:upload-rate:";
    private static final int UPLOAD_RATE_LIMIT_SECONDS = 60;
    private static final long UPLOAD_RATE_LIMIT_COUNT = 10L;

    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties properties;
    private final RedisCache redisCache;

    @Override
    public ObjectStoragePresignUploadVo createUploadUrl(ObjectStoragePresignUploadRequest request, Long distUserId) {
        ensurePublicAccessPolicy(request.getAccessPolicy());
        ensureUploadRateLimit(distUserId);
        ObjectStoragePresignUploadVo result = objectStorageService.createPresignedPutUrl(request);

        ObjectStorageUploadIntent uploadIntent = new ObjectStorageUploadIntent();
        uploadIntent.setDistUserId(distUserId);
        uploadIntent.setBucket(result.getBucket());
        uploadIntent.setObjectKey(result.getObjectKey());
        uploadIntent.setContentType(result.getContentType());
        uploadIntent.setSize(result.getSize());
        redisCache.setCacheObject(buildUploadIntentKey(result.getBucket(), result.getObjectKey()), uploadIntent,
                resolveUploadIntentTtlSeconds(), TimeUnit.SECONDS);
        return result;
    }

    @Override
    public ObjectStorageUploadVo confirmUpload(String bucket, String objectKey, Long distUserId) {
        ensurePublicBucket(bucket);
        String uploadIntentKey = buildUploadIntentKey(bucket, objectKey);
        ObjectStorageUploadIntent uploadIntent = redisCache.getCacheObject(uploadIntentKey);
        if (uploadIntent == null || !distUserId.equals(uploadIntent.getDistUserId())
                || !bucket.equals(uploadIntent.getBucket()) || !objectKey.equals(uploadIntent.getObjectKey())) {
            throw new ServiceException("上传申请不存在、已过期或不属于当前用户");
        }

        ObjectStorageUploadVo result = objectStorageService.confirmUpload(
                bucket, objectKey, uploadIntent.getSize(), uploadIntent.getContentType());
        // 仅在成功转入正式对象键后消费上传意图；临时存储故障时允许客户端在 TTL 内重试。
        redisCache.deleteObject(uploadIntentKey);
        return result;
    }

    private void ensurePublicAccessPolicy(ObjectStorageAccessPolicy accessPolicy) {
        if (accessPolicy != null && accessPolicy != ObjectStorageAccessPolicy.PUBLIC) {
            throw new ServiceException("通用对象存储接口只允许上传公开文件");
        }
    }

    private void ensurePublicBucket(String bucket) {
        if (!properties.getPublicBucket().trim().equals(bucket.trim())) {
            throw new ServiceException("通用对象存储接口不允许确认私有文件桶");
        }
    }

    private String buildUploadIntentKey(String bucket, String objectKey) {
        return UPLOAD_INTENT_CACHE_PREFIX + bucket + ":" + objectKey;
    }

    private void ensureUploadRateLimit(Long distUserId) {
        String rateLimitKey = UPLOAD_RATE_LIMIT_CACHE_PREFIX + distUserId;
        Long requestCount = redisCache.redisTemplate.opsForValue().increment(rateLimitKey);
        if (requestCount != null && requestCount == 1L) {
            redisCache.expire(rateLimitKey, UPLOAD_RATE_LIMIT_SECONDS, TimeUnit.SECONDS);
        }
        if (requestCount == null || requestCount > UPLOAD_RATE_LIMIT_COUNT) {
            throw new ServiceException("上传申请过于频繁，请稍后再试");
        }
    }

    private int resolveUploadIntentTtlSeconds() {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(60L, properties.getPresignPutExpireSeconds()));
    }
}
