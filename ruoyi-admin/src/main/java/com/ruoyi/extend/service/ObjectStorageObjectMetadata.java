package com.ruoyi.extend.service;

import lombok.Data;

import java.util.Collections;
import java.util.Map;

/** 对象存储 HeadObject 的最小跨厂商结果。 */
@Data
public class ObjectStorageObjectMetadata {
    private String bucket;
    private String objectKey;
    private long size;
    private String etag;
    private String contentType;
    private Map<String, String> metadata = Collections.emptyMap();
}
