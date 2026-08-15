package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

/** 后台 APK 上传结果，安装包摘要与对象存储 ETag 分开表达。 */
@Data
@Builder
public class AppPackageUploadVO {
    private String objectKey;
    private String accessUrl;
    private Long size;
    private String sha256;
}
