package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class ChargingStationPageDTO {
    private Integer pageNum;
    private Integer pageSize;
    private String stationName;
    private String stationCode;
    /**
     * 当前请求客户端 IP。
     *
     * <p>App 充电站列表需要返回“当前 IP 到站点”的直线距离。这里不要求前端传坐标，而是由控制器
     * 从请求中解析 IP，服务层再通过高德 IP 定位拿到大致坐标后计算距离。为空时仍按原逻辑返回列表，
     * 距离字段保持为空，兼容定位失败、内网调试和未授权场景。</p>
     */
    private String clientIp;
    /**
     * 城市名称。App 侧会先通过高德 IP 定位拿到城市，再按城市筛选附近站点；
     * 为空时保留原有全量正常站点列表，兼容定位失败或未授权场景。
     */
    private String city;
}
