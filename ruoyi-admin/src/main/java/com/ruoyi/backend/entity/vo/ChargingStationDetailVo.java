package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.ChargingBillingMode;
import com.ruoyi.backend.enums.ChargingInterfaceType;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 充电站详情页 VO（含桩列表、实时状态、费用信息）
 */
@Data
public class ChargingStationDetailVo {

    // ================== 站点基本信息 ==================
    /** 充电站ID */
    private Long stationId;

    /** 站点名称，如：星光大道停车场充电站 */
    private String stationName;

    /** 充电桩编号（当前选中桩的编号），如：CP-20231205-001 */
    private String pileCode;

    /** 站点整体可用状态：0可用 1不可用 */
    private Integer status;

    /** 状态文案：可用/不可用 */
    private String statusText;

    /** 省 */
    private String province;

    /** 市 */
    private String city;

    /** 区/县 */
    private String district;

    /** 详细地址 */
    private String address;

    /**
     * 经度。详情页静态地图和后续导航入口需要使用站点原始坐标。
     */
    private BigDecimal longitude;

    /**
     * 纬度。与 longitude 一起由前端决定展示、导航或距离计算方式。
     */
    private BigDecimal latitude;

    /** 营业时间 */
    private String businessHours;

    /** 距离当前用户（km），如：1.2 */
    private BigDecimal distance;

    /** 站点图片 */
    private String stationImage;

    // ================== 桩统计 ==================
    /** 总桩数 */
    private Integer totalPiles;

    /** 可用桩数 */
    private Integer availablePiles;

    /** 电费和服务费共用的计费模式。 */
    private ChargingBillingMode billingMode;

    private ChargingBillingMode electricityFeeBillingMode;

    private ChargingBillingMode serviceFeeBillingMode;

    /** 可用状态文案，如：3/6 可用 */
    private String availableText;

    // ================== 桩列表 ==================
    /** 充电桩列表 */
    private List<PileItemVo> pileList;

    // ================== 当前选中桩的充电规格 ==================
    /** 充电类型：0直流快充 1交流慢充 */
    private ChargeType chargeType;

    /** 充电类型文案，如：直流快充 */
    private ChargeType chargeTypeText;

    /** 额定功率（kW），如：120 */
    private BigDecimal powerKw;

    /** 输出电压范围，如：200V-750V */
    private String voltageRange;

    /** 输出电流范围，如：0-250A */
    private String currentRange;

    /** 接口类型，如：国标GB/T */
    private ChargingInterfaceType interfaceType;

    // ================== 当前选中桩的实时状态 ==================
    /** 当前电压（V），如：220 */
    private BigDecimal currentVoltage;

    /** 当前功率（kW），如：117 */
    private BigDecimal currentPower;

    /** 接口温度（°C），如：37 */
    private BigDecimal interfaceTemp;

    /** 运行时长文案，如：328天 */
    private String runningDurationText;

    /** 实时状态更新时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime realtimeUpdateTime;

    // ================== 费用信息 ==================
    /** 服务费（元/度），如：0.80 */
    private BigDecimal serviceFee;

    /** 电费（元/度），如：0.65 */
    private BigDecimal electricityFee;

    /** 停车费（元/小时），如：8.00 */
    private BigDecimal parkingFee;

    /** 两项费用模式一致时的合计单价；混合模式返回 null。 */
    private BigDecimal totalUnitFee;

    /** 费用信息更新时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime feeUpdateTime;
}
