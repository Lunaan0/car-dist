package com.ruoyi.backend.entity.dto;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

@Data
public class ChargingStationAdminSaveDTO {

    private Long id;

    @NotBlank(message = "充电站名称不能为空")
    private String stationName;

    @NotBlank(message = "充电站编码不能为空")
    private String stationCode;

    @NotNull(message = "运营类型不能为空")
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

    /** 计费模式：0-按度，1-按时。电费和服务费必须共用该模式。 */
    private Integer billingMode;

    /** 电费计费方式：0按度，1按时。 */
    private Integer electricityFeeBillingMode;

    /** 服务费计费方式：0按度，1按时。 */
    private Integer serviceFeeBillingMode;

    private BigDecimal serviceFee;

    private BigDecimal electricityFee;

    private BigDecimal parkingFee;

    @jakarta.validation.constraints.DecimalMin(value = "0", message = "电费成本不能小于0")
    private BigDecimal electricityCost;
    @jakarta.validation.constraints.DecimalMin(value = "0", message = "服务费成本不能小于0")
    private BigDecimal serviceCost;
    @jakarta.validation.constraints.DecimalMin(value = "0", message = "停车费成本不能小于0")
    private BigDecimal parkingCost;

    private String tags;

    private String status;

    private String remark;
}
