package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

@Data
public class AppMapLocationVo implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 城市编码。
     *
     * <p>注意：该字段来自高德 `citycode`，实际是城市电话区号，例如南昌返回 `0791`，不是六位行政区编码。</p>
     */
    private String cityCode;

    /**
     * 行政区 adcode。
     */
    private String adcode;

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
     * 格式化后的完整地址。
     */
    private String fullAddress;
}