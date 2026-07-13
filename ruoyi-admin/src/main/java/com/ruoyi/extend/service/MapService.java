package com.ruoyi.extend.service;

import com.ruoyi.backend.entity.vo.AppMapGeoCodeVo;
import com.ruoyi.backend.entity.vo.AppMapDistanceVo;
import com.ruoyi.backend.entity.vo.AppMapLocationVo;
import com.ruoyi.extend.entity.vo.GaodeIpLocationVo;

import java.util.List;

/**
 * 腾讯地图服务接口。
 *
 * @author Liuwl
 * @since 2026-07-02
 */
public interface MapService {

    /**
     * 根据经纬度反查地址信息（逆地理编码）。
     *
     * @param location       经纬度，格式为"经度,纬度"
     * @param coordinateType 坐标系类型，如 gcj02、gps，可选
     * @return 地址信息
     */
    AppMapLocationVo reverseGeocoding(String location, String coordinateType);

    /**
     * 根据地址查询经纬度（地理编码）。
     *
     * @param address 地址全文
     * @param city    城市名称、城市电话区号或行政区 adcode，可选
     * @return 经纬度信息
     */
    AppMapGeoCodeVo geocoding(String address, String city);

    /**
     * 测量起点到终点的距离。
     *
     * <p>当前业务只有高德实现具备测距能力，因此这里保留默认实现，避免腾讯地图实现类被迫暴露一个
     * 实际不可用的接口。调用方需要使用高德服务 Bean。</p>
     *
     * @param origins 起点坐标，格式为“经度,纬度”，多个起点使用英文竖线分隔
     * @param destination 终点坐标，格式为“经度,纬度”
     * @param type 距离类型，0 直线距离、1 驾车距离、3 步行距离；为空时由实现选择默认值
     * @return 测距结果列表
     */
    default List<AppMapDistanceVo> distance(String origins, String destination, Integer type) {
        return List.of();
    }

    /**
     * IP定位
     * @param ip 用户IP地址（可选，不传则自动获取请求IP）
     * @return IP定位信息
     */
    GaodeIpLocationVo ipLocation(String ip);

    /**
     * 获取静态地图图片的本地访问URL。
     *
     * <p>若请求包含 markers / labels / paths，则 location 和 zoom 可选；
     * 否则 location 和 zoom 必填。</p>
     *
     * @param location 地图中心点坐标
     * @param zoom     缩放级别
     * @param size     图片尺寸
     * @param scale    清晰度
     * @param markers  标注
     * @param labels   标签
     * @param paths    折线/多边形
     * @param traffic  是否显示实时路况
     * @return 本地图片访问URL，如 /staticmap/abc123.png
     */
    default String staticMap(String location, Integer zoom, String size, Integer scale,
                     String markers, String labels, String paths, Integer traffic){
        return "未实现";
    };
}
