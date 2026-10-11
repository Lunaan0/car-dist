package com.ruoyi.extend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author Liuwl
 * @since 2026/7/2
 */
@ConfigurationProperties(prefix = "gaode.amap")
@Configuration
@Data
public class GaodeMapProperties {
    private boolean enabled = true;        // 开关
    private String key;                    // 高德 Key
    private String reverseGeocodeUrl = "https://restapi.amap.com/v3/geocode/regeo";
    private String coordinateConvertUrl = "https://restapi.amap.com/v3/assistant/coordinate/convert";
    private String geocodeUrl = "https://restapi.amap.com/v3/geocode/geo";
    private String distanceUrl = "https://restapi.amap.com/v3/distance";
    private long timeoutMs = 3000;         // 3秒超时
    private long cacheSeconds = 86400;     // 缓存1天
    /**
     * 高德IP定位接口地址。
     */
    private String ipLocationUrl = "https://restapi.amap.com/v3/ip";

    /**
     * 高德静态地图接口地址。
     */
    private String staticMapUrl = "https://restapi.amap.com/v3/staticmap";

    /**
     * 静态地图本地存储路径。
     *
     * <p>相对于工作目录，例如 ./upload/staticmap</p>
     */
    private String staticMapStoragePath = "./upload/staticmap";


}
