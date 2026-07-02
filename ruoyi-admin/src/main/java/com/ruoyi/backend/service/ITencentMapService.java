package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppMapGeoCodeVo;
import com.ruoyi.backend.entity.vo.AppMapLocationVo;

/**
 * 腾讯地图服务接口。
 *
 * @author Liuwl
 * @since 2026-07-02
 */
public interface ITencentMapService {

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
}