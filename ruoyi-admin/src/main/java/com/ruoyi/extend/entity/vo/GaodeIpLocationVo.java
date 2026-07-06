package com.ruoyi.extend.entity.vo;

import lombok.Data;

@Data
public class GaodeIpLocationVo {
    /** 省份 */
    private String province;
    /** 城市 */
    private String city;
    /** 城市编码 */
    private String adcode;
    /** 矩形区域（左下角,右上角坐标） */
    private String rectangle;
}