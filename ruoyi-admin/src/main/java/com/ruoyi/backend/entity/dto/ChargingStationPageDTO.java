package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class ChargingStationPageDTO {
    private Integer pageNum;
    private Integer pageSize;
    private String stationName;
    private String stationCode;
}