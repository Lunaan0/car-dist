package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 应用端地图地理编码结果。
 *
 * @author qiumo
 */
@Data
public class AppMapGeoCodeVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 经度。
     */
    private String longitude;

    /**
     * 纬度。
     */
    private String latitude;

    /**
     * 原始坐标串，格式为“经度,纬度”。
     */
    private String location;

    /**
     * 行政区划 adcode。
     */
    private String adcode;

    /**
     * 城市电话区号。
     *
     * <p>注意：该字段来自高德 `citycode`，例如南昌返回 `0791`，不是六位行政区编码。</p>
     */
    private String cityCode;

    /**
     * 省名称。
     */
    private String province;

    /**
     * 市名称。
     */
    private String city;

    /**
     * 区名称。
     */
    private String district;

    /**
     * 完整地址。
     */
    private String fullAddress;
}
