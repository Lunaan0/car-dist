package com.ruoyi.extend.service;

/**
 * 高德地图服务契约。
 */
public interface GaodeMapService extends MapService {

    /**
     * 将非高德坐标转换为高德 GCJ-02 坐标。
     *
     * @param location 经纬度，格式为“经度,纬度”
     * @param coordinateType 原始坐标系，目前支持 gps、gcj02
     * @return 高德坐标，格式为“经度,纬度”
     */
    String convertCoordinates(String location, String coordinateType);
}