package com.ruoyi.backend.entity.dto;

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
}
