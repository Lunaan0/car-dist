package com.ruoyi.extend.entity.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 前端直传的短期上传意图。
 *
 * <p>该对象仅保存在 Redis 中，用于把签名地址、申请用户和预期对象元数据绑定在一起。</p>
 */
@Data
public class ObjectStorageUploadIntent implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long distUserId;

    private String bucket;

    private String objectKey;

    private String contentType;

    private long size;
}
