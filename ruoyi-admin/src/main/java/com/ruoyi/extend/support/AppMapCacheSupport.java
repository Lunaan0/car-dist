package com.ruoyi.extend.support;

import com.ruoyi.common.utils.StringUtils;

public class AppMapCacheSupport {
    private static final String APP_MAP_CACHE_PREFIX = "maintenance:map";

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
        return APP_MAP_CACHE_PREFIX + "regeo:" + normalize(normalized) + ":" + normalize(coordinateType);
    }

    /**
     * 构建地理编码缓存 Key。
     *
     * @param address 地址全文
     * @param city 城市名称、城市电话区号或行政区 adcode
     * @return Redis Key
     */
    public static String buildGeocodeCacheKey(String address, String city) {
        return APP_MAP_CACHE_PREFIX + "geo:" + normalize(address) + ":" + normalize(city);
    }

    /**
     * 构建高德距离测量缓存 Key。
     *
     * <p>origins 支持多个起点坐标，直接规整整个字符串可以保留高德原有的起终点对应关系；
     * type 参与缓存，避免直线距离、驾车距离、步行距离互相命中。</p>
     *
     * @param origins 起点坐标，多个坐标用英文竖线分隔
     * @param destination 终点坐标
     * @param type 距离类型，0 直线距离、1 驾车距离、3 步行距离
     * @return Redis Key
     */
    public static String buildDistanceCacheKey(String origins, String destination, Integer type) {
        return APP_MAP_CACHE_PREFIX + "distance:"
                + normalize(origins) + ":" + normalize(destination) + ":" + normalize(String.valueOf(type));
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

    /**
     * 构建IP定位缓存 Key。
     *
     * @param ip IP地址
     * @return Redis Key
     */
    public static String buildIpLocationCacheKey(String ip) {
        return APP_MAP_CACHE_PREFIX + "ip:" + normalize(ip);
    }

    /**
     * 构建静态地图缓存 Key。
     *
     * @param location  地图中心点
     * @param zoom      缩放级别
     * @param size      图片尺寸
     * @param scale     清晰度
     * @param markers   标注
     * @param labels    标签
     * @param paths     折线/多边形
     * @param traffic   是否显示路况
     * @return Redis Key
     */
    public static String buildStaticMapCacheKey(String location, Integer zoom, String size,
                                                Integer scale, String markers, String labels,
                                                String paths, Integer traffic) {
        return APP_MAP_CACHE_PREFIX + "static:"
                + normalize(location) + ":" + normalize(String.valueOf(zoom))
                + ":" + normalize(size) + ":" + normalize(String.valueOf(scale))
                + ":" + normalize(markers) + ":" + normalize(labels)
                + ":" + normalize(paths) + ":" + normalize(String.valueOf(traffic));
    }
}
