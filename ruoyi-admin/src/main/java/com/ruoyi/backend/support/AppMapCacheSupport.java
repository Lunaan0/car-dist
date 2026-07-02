package com.ruoyi.backend.support;

import com.ruoyi.common.utils.StringUtils;

public class AppMapCacheSupport {
    private static final String CACHE_PREFIX = "maintenance:map";

    private AppMapCacheSupport() {
    }

    /**
     * 构建逆地理缓存 Key。
     *
     * @param location 经纬度，格式为“经度,纬度”
     * @param coordinateType 坐标系类型
     * @return Redis Key
     */
    public static String buildReverseGeocodeCacheKey(String location, String coordinateType) {
        String normalized = normalizeLocation(location);  // → "116.407,39.904"
        return CACHE_PREFIX + "regeo:" + normalize(normalized) + ":" + normalize(coordinateType);
    }

    /**
     * 构建地理编码缓存 Key。
     *
     * @param address 地址全文
     * @param city 城市名称、城市电话区号或行政区 adcode
     * @return Redis Key
     */
    public static String buildGeocodeCacheKey(String address, String city) {
        return CACHE_PREFIX + "geo:" + normalize(address) + ":" + normalize(city);
    }

    /** 经纬度保留 3 位小数，让相近坐标命中同一缓存 */
    private static String normalizeLocation(String location) {
        String[] parts = location.split(",");
        double lng = Math.round(Double.parseDouble(parts[0]) * 1000) / 1000.0;
        double lat = Math.round(Double.parseDouble(parts[1]) * 1000) / 1000.0;
        return lng + "," + lat;
    }

    /**
     * 统一规整缓存片段。
     *
     * @param rawValue 原始值
     * @return 规整后的缓存片段
     */
    private static String normalize(String rawValue) {
        if (StringUtils.isBlank(rawValue)) {
            return "_";
        }
        return StringUtils.trim(rawValue).replace(" ", "");
    }
}