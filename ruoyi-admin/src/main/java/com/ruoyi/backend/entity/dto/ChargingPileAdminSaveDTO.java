package com.ruoyi.backend.entity.dto;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

@Data
public class ChargingPileAdminSaveDTO {

    private Long id;

    @NotNull(message = "所属充电站不能为空")
    private Long stationId;

    @NotBlank(message = "充电桩编号不能为空")
    private String pileNo;

    private String pileName;

    @NotNull(message = "充电类型不能为空")
    private Integer chargeType;

    @NotNull(message = "电流类型不能为空")
    private Integer currentType;

    private BigDecimal powerKw;

    @NotNull(message = "接口标准不能为空")
    private Integer interfaceType;

    private BigDecimal voltageMin;

    private BigDecimal voltageMax;

    private BigDecimal currentMax;

    @NotNull(message = "设备状态不能为空")
    private Integer status;

    private Integer sortOrder;
}
