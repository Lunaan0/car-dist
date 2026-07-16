package com.ruoyi.extend.entity.vo;

import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import lombok.Data;

/**
 * 对象存储上传或确认结果。
 *
 * <p>业务表应保存 bucket、objectKey 和 accessPolicy，不应保存 accessUrl。
 * accessUrl 对公开文件是稳定直链，对私有文件是会过期的预签名地址。</p>
 */
@Data
public class ObjectStorageUploadVo {

    private String bucket;

    private String objectKey;

    private String originalFilename;

    private String contentType;

    private long size;

    private String etag;

    private ObjectStorageAccessPolicy accessPolicy;

    private String accessUrl;
}
