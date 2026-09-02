package com.ruoyi.backend.entity.vo;

import lombok.Data;
import java.math.BigDecimal;
import com.ruoyi.backend.enums.ChargingOperatorType;

/** 后台充电站维护对象，包含成本配置；用户端站点 VO 不复用该类型。 */
@Data
public class ChargingStationAdminVo {
    private Long id;
    private String stationName;
    private String stationCode;
    private ChargingOperatorType operatorType;
    private String province;
    private String city;
    private String district;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String businessHours;
    private String imageUrl;
    private BigDecimal rating;
    private Integer totalPiles;
    private Integer availablePiles;
    private Integer billingMode;
    private Integer electricityFeeBillingMode;
    private Integer serviceFeeBillingMode;
    private BigDecimal electricityFee;
    private BigDecimal serviceFee;
    private BigDecimal parkingFee;
    private BigDecimal electricityCost;
    private BigDecimal serviceCost;
    private BigDecimal parkingCost;
    private String tags;
    private String status;
    private String remark;
}
