package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ChargingConfirmVo {
    private Long stationId;
    private Long pileId;
    private String pileNo;
    private Integer status;
    private String statusText;

    private String stationName;        // 站点名
    private String businessHours;      // 营业时间 ← 新增

    private BigDecimal pricePerKwh;    // 单价
    private BigDecimal currentA;       // 电流
    private BigDecimal voltage;        // 电压
    private BigDecimal powerKw;        // 功率
}
