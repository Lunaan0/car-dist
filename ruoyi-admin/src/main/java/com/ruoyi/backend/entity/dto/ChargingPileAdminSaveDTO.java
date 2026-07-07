package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ChargingPileAdminSaveDTO {

    private Long id;

    private Long stationId;

    private String pileNo;

    private String pileName;

    private Integer chargeType;

    private Integer currentType;

    private BigDecimal powerKw;

    private Integer interfaceType;

    private BigDecimal voltageMin;

    private BigDecimal voltageMax;

    private BigDecimal currentMax;

    private Integer status;

    private Integer sortOrder;
}
