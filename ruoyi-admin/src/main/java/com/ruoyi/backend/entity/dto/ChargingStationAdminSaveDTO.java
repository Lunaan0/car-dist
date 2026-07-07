package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ChargingStationAdminSaveDTO {

    private Long id;

    private String stationName;

    private String stationCode;

    private Integer operatorType;

    private String province;

    private String city;

    private String district;

    private String address;

    private BigDecimal longitude;

    private BigDecimal latitude;

    private String businessHours;

    private String imageUrl;

    private BigDecimal rating;

    private BigDecimal serviceFee;

    private BigDecimal electricityFee;

    private BigDecimal parkingFee;

    private String tags;

    private String status;

    private String remark;
}
