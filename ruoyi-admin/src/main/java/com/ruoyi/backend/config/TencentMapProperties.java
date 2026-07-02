package com.ruoyi.backend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "tencent.amap")
public class TencentMapProperties {
    /** 是否启用 */
    private boolean enabled = true;
    /** 腾讯地图 Key（API 端） */
    private String key;
    /** 逆地理编码 URL */
    private String reverseGeocodeUrl = "https://apis.map.qq.com/ws/geocoder/v1/";
    /** 关键词输入提示 URL */
    private String suggestionUrl = "https://apis.map.qq.com/ws/place/v1/suggestion";
    /** 地理编码 URL（地址→经纬度） */
    private String geocodeUrl = "https://apis.map.qq.com/ws/geocoder/v1/";
    /** HTTP 超时（毫秒） */
    private long timeoutMs = 3000;
    /** Redis 缓存时长（秒），默认 1 天 */
    private long cacheSeconds = 86400;
}