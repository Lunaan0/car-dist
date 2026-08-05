package com.ruoyi.extend.config;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.service.ISysConfigService;
import lombok.Data;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import java.util.ArrayList;
import java.util.List;

/**
 * S3-compatible object storage configuration.
 *
 * <p>RustFS and Tencent COS keep independent connection settings. The active provider is
 * selected by {@value #ACTIVE_PROVIDER_CONFIG_KEY} in sys_config, so changes made through
 * the system configuration page take effect for subsequent storage requests without a restart.
 * Access keys remain deployment environment configuration and are never stored in sys_config.</p>
 */
@Configuration
@ConfigurationProperties(prefix = "object-storage")
public class S3ObjectStorageProperties {

    public static final String ACTIVE_PROVIDER_CONFIG_KEY = "object.storage.provider";
    public static final String PROVIDER_RUSTFS = "rustfs";
    public static final String PROVIDER_COS = "cos";

    /** Fallback when the database parameter has not yet been initialized. */
    private String defaultProvider = PROVIDER_RUSTFS;

    private ProviderProperties rustfs = new ProviderProperties();
    private ProviderProperties cos = new ProviderProperties();

    @Autowired(required = false)
    @Lazy
    private ISysConfigService sysConfigService;

    public String getDefaultProvider() {
        return defaultProvider;
    }

    public void setDefaultProvider(String defaultProvider) {
        this.defaultProvider = defaultProvider;
    }

    public ProviderProperties getRustfs() {
        return rustfs;
    }

    public void setRustfs(ProviderProperties rustfs) {
        this.rustfs = rustfs;
    }

    public ProviderProperties getCos() {
        return cos;
    }

    public void setCos(ProviderProperties cos) {
        this.cos = cos;
    }

    /**
     * Resolves the provider for the current request. SysConfigService reads its Redis cache,
     * and updates to the configuration page refresh that cache immediately.
     */
    public String getActiveProvider() {
        String provider = sysConfigService == null ? null
                : sysConfigService.selectConfigByKey(ACTIVE_PROVIDER_CONFIG_KEY);
        if (StringUtils.isBlank(provider)) {
            provider = defaultProvider;
        }
        provider = provider.trim().toLowerCase();
        if (!PROVIDER_RUSTFS.equals(provider) && !PROVIDER_COS.equals(provider)) {
            throw new ServiceException("对象存储提供方配置无效，仅支持 rustfs 或 cos");
        }
        return provider;
    }

    public boolean isEnabled() {
        return getActiveProperties().isEnabled();
    }

    public String getEndpoint() {
        return getActiveProperties().getEndpoint();
    }

    public String getAccessKey() {
        return getActiveProperties().getAccessKey();
    }

    public String getSecretKey() {
        return getActiveProperties().getSecretKey();
    }

    public String getRegion() {
        return getActiveProperties().getRegion();
    }

    public boolean isPathStyleAccessEnabled() {
        return getActiveProperties().isPathStyleAccessEnabled();
    }

    public boolean isAutoCreateBucket() {
        return getActiveProperties().isAutoCreateBucket();
    }

    /**
     * Whether the public and private access policies may share one physical bucket.
     * This does not make private objects public: private reads still require the existing
     * business authorization and use short-lived pre-signed URLs.
     */
    public boolean isAllowSharedBucket() {
        return getActiveProperties().isAllowSharedBucket();
    }

    public String getPublicBucket() {
        return getActiveProperties().getPublicBucket();
    }

    public String getPrivateBucket() {
        return getActiveProperties().getPrivateBucket();
    }

    public String getPublicUrlPrefix() {
        return getActiveProperties().getPublicUrlPrefix();
    }

    public long getPresignGetExpireSeconds() {
        return getActiveProperties().getPresignGetExpireSeconds();
    }

    public long getPresignPutExpireSeconds() {
        return getActiveProperties().getPresignPutExpireSeconds();
    }

    public long getMaxFileSizeBytes() {
        return getActiveProperties().getMaxFileSizeBytes();
    }

    public List<String> getAllowedFileExtensions() {
        return getActiveProperties().getAllowedFileExtensions();
    }

    public List<String> getAllowedContentTypes() {
        return getActiveProperties().getAllowedContentTypes();
    }

    public List<String> getDirectUploadAllowedContentTypes() {
        return getActiveProperties().getDirectUploadAllowedContentTypes();
    }

    private ProviderProperties getActiveProperties() {
        return PROVIDER_COS.equals(getActiveProvider()) ? cos : rustfs;
    }

    @Data
    public static class ProviderProperties {
        private boolean enabled = true;
        private String endpoint;
        private String accessKey;
        private String secretKey;
        private String region;
        private boolean pathStyleAccessEnabled;
        private boolean autoCreateBucket;
        private boolean allowSharedBucket;
        private String publicBucket = "ruoyi-files";
        private String privateBucket;
        private String publicUrlPrefix;
        private long presignGetExpireSeconds = 300L;
        private long presignPutExpireSeconds = 600L;
        private long maxFileSizeBytes = 100L * 1024L * 1024L;
        private List<String> allowedFileExtensions = new ArrayList<>(List.of(
                "jpg", "jpeg", "png", "webp", "mp4", "pdf",
                "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt"
        ));
        private List<String> allowedContentTypes = new ArrayList<>(List.of(
                "image/jpeg", "image/png", "image/webp", "video/mp4", "application/pdf", "text/plain",
                "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        ));
        private List<String> directUploadAllowedContentTypes = new ArrayList<>(List.of(
                "image/jpeg", "image/png", "image/webp", "application/pdf"
        ));
    }
}
