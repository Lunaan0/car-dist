package com.ruoyi.extend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * S3 兼容对象存储配置。
 *
 * <p>RustFS、MinIO 和多数私有对象存储网关都可以通过此配置接入。业务代码只依赖对象存储服务，
 * 不直接感知 RustFS；后续切换为其他 S3 兼容服务时通常只需调整配置。</p>
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "object-storage.s3")
public class S3ObjectStorageProperties {

    /** 是否启用对象存储。 */
    private boolean enabled = true;

    /** S3 API 地址，例如 http://localhost:9000。 */
    private String endpoint = "http://localhost:9000";

    /** 项目专用的 Access Key。 */
    private String accessKey;

    /** 项目专用的 Secret Key。 */
    private String secretKey;

    /** S3 SDK 必填的区域标识。 */
    private String region = "us-east-1";

    /** RustFS 等内网 S3 服务通常使用 path-style 访问。 */
    private boolean pathStyleAccessEnabled = true;

    /** 本地联调可开启；生产环境应由运维预先创建桶并配置 Bucket Policy。 */
    private boolean autoCreateBucket;

    /** 公开文件桶，用于二维码、公开图片等可长期直链访问的文件。 */
    private String publicBucket = "ruoyi-files";

    /** 私有文件桶，用于证件、合同等敏感文件；留空时禁止私有文件上传。 */
    private String privateBucket;

    /**
     * 公开桶对象的访问前缀，必须已包含桶名，例如 http://localhost:9000/ruoyi-files。
     * 留空时按 endpoint/publicBucket 自动拼接 path-style 地址。
     */
    private String publicUrlPrefix;

    /** 私有对象预签名读取地址有效期，单位秒。 */
    private long presignGetExpireSeconds = 300L;

    /** 前端直传的预签名上传地址有效期，单位秒。 */
    private long presignPutExpireSeconds = 600L;

    /** 单文件上限，仍应同时受 spring.servlet.multipart 配置约束。 */
    /** 营销短视频场景沿用管理端 100MB 上传上限，生产环境可通过配置进一步收紧。 */
    private long maxFileSizeBytes = 100L * 1024L * 1024L;

    /** 允许上传的扩展名白名单，不带点。 */
    private List<String> allowedFileExtensions = new ArrayList<>(List.of(
            "jpg", "jpeg", "png", "webp", "mp4", "pdf",
            "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt"
    ));

    /** 允许上传的 MIME 类型白名单。 */
    private List<String> allowedContentTypes = new ArrayList<>(List.of(
            "image/jpeg", "image/png", "image/webp", "video/mp4", "application/pdf", "text/plain",
            "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    ));

    /**
     * 前端直传确认只读取对象起始字节验证内容，因此仅开放可通过固定文件头可靠识别的类型。
     * Office 和文本文件继续通过后端中转上传，避免仅凭客户端声明判断文件格式。
     */
    private List<String> directUploadAllowedContentTypes = new ArrayList<>(List.of(
            "image/jpeg", "image/png", "image/webp", "application/pdf"
    ));
}
