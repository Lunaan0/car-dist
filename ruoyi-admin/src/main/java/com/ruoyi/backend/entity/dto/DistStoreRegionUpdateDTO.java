package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 后台补录门店结构化行政区域；区域可暂缺，但不允许提交跨层级编码。 */
@Data
public class DistStoreRegionUpdateDTO {
    private String provinceName;
    private String cityName;
    private String districtName;
    private String provinceCode;
    private String cityCode;
    private String districtCode;
}
