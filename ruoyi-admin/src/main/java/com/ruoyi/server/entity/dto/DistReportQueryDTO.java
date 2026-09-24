package com.ruoyi.server.entity.dto;

import lombok.Data;

import java.util.List;

@Data
public class DistReportQueryDTO {

    private String beginDate;

    private String endDate;

    private String provinceName;

    private String cityName;

    private String districtName;

    private Integer level;

    private List<String> businessTypes;

    /** 当前报表子视图：new_car/register/delivery/performance/after_sale/store。为空时兼容综合总览。 */
    private String viewType;
}
