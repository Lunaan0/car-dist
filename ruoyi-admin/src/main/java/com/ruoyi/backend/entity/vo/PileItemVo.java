package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.ChargingInterfaceType;
import com.ruoyi.backend.enums.CurrentType;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 桩列表单项 VO
 */
@Data
public class PileItemVo {

    /** 充电桩ID */
    private Long pileId;

    private Long stationId;

    /** 桩编号，如：01号桩 */
    private String pileNo;

    /** OCPP 协议设备标识，仅供运营端配置和排查使用。 */
    private String ocppChargePointId;

    /** 桩名称，如：01号桩 */
    private String pileName;

    /** 电流类型：0直流 1交流 */
    private Integer currentType;
    private Integer chargeType;
    private Integer interfaceTypeCode;
    private ChargeType chargeTypeText;

    /** 电流类型文案，如：国标直流 */
    private CurrentType currentTypeText;
    private ChargingInterfaceType interfaceType;

    /** 功率（kW），如：120 */
    private BigDecimal powerKw;
    private BigDecimal voltageMin;
    private BigDecimal voltageMax;
    private BigDecimal currentMax;
    private Integer sortOrder;

    /** 状态：0可用 1占用中 2故障 3维修中 */
    private Integer status;

    /** 状态文案：可用/占用/故障/维修中 */
    private String statusText;

    /** 状态颜色：green/orange/red/gray（前端可直接用） */
    private String statusColor;
}
