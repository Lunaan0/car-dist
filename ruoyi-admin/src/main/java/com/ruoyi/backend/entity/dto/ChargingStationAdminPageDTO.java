package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class ChargingStationAdminPageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String stationName;

    private String stationCode;

    private Integer operatorType;

    private String city;

    private String status;
}
