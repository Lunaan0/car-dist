package com.ruoyi.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author Liuwl
 * @since 2026/7/2
 */
@ConfigurationProperties(prefix = "amap")
@Configuration
public class AmapProperties {
    private boolean enabled = true;        // 开关
    private String key;                    // 高德 Key
    private String reverseGeocodeUrl = "https://restapi.amap.com/v3/geocode/regeo";
    private String geocodeUrl = "https://restapi.amap.com/v3/geocode/geo";
    private long timeoutMs = 3000;         // 3秒超时
    private long cacheSeconds = 86400;     // 缓存1天
}
