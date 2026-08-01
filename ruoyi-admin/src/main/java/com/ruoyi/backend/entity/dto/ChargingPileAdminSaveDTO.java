package com.ruoyi.backend.entity.dto;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

@Data
public class ChargingPileAdminSaveDTO {

    private Long id;

    @NotNull(message = "所属充电站不能为空")
    private Long stationId;

    @NotBlank(message = "充电桩编号不能为空")
    private String pileNo;

    @NotBlank(message = "OCPP设备标识不能为空")
    @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._:-]{0,63}$",
        message = "OCPP设备标识只能包含字母、数字、点、下划线、连字符和冒号，且长度不超过64")
    private String ocppChargePointId;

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
