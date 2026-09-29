package com.ruoyi.server.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.net.URI;

/** 推广 H5 地址配置。非法配置时回退到默认正式域名。 */
@Data
@Component
@ConfigurationProperties(prefix = "promotion")
public class PromotionProperties {
    private static final String DEFAULT_H5_BASE_URL = "https://aiku.car.com";
    private String h5BaseUrl = DEFAULT_H5_BASE_URL;
    /** App 安装包地址由部署环境提供；空值表示落地页只展示推广码和打开 App 入口。 */
    private String appDownloadUrl = "";

    public String normalizedH5BaseUrl() {
        String value = h5BaseUrl == null ? "" : h5BaseUrl.trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        try {
            URI uri = URI.create(value);
            if (("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                && uri.getHost() != null) return value;
        } catch (IllegalArgumentException ignored) {
            // 配置非法时回退默认地址。
        }
        return DEFAULT_H5_BASE_URL;
    }

    public String normalizedAppDownloadUrl() {
        String value = appDownloadUrl == null ? "" : appDownloadUrl.trim();
        try {
            URI uri = URI.create(value);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null) return value;
        } catch (IllegalArgumentException ignored) {
            // 下载地址未配置或格式非法时不向用户展示无法使用的下载按钮。
        }
        return "";
    }
}
