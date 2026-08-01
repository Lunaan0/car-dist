package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import com.ruoyi.backend.enums.ChargingBillingMode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Date;

/**
 * App 充电订单详情。
 *
 * <p>详情页需要同时展示订单结算信息、站点信息、充电桩信息和实时快照信息。
 * 电流、电压、SOC 等实时指标只存在于快照表；历史订单如果没有快照记录，前端会用空值展示为 "--"，
 * 订单金额、电量和充电桩额定功率则优先使用订单/桩主表做兜底。</p>
 */
@Data
public class AppChargingOrderDetailVO {

    /** 订单ID */
    private Long id;

    /** 订单编号 */
    private String orderNo;

    /** 充电站ID */
    private Long stationId;

    /** 充电站名称 */
    private String stationName;

    /** 充电站地址 */
    private String stationAddress;

    /** 充电桩ID */
    private Long pileId;

    /** 充电桩编号 */
    private String pileNo;

    /** 充电桩展示名称 */
    private String pileName;

    /** 设备编号，当前业务用充电桩编号作为设备编号展示 */
    private String deviceNo;

    /** 充电桩额定功率，单位：kW */
    private BigDecimal pilePowerKw;

    /** 当前电流，单位：A */
    private BigDecimal currentA;

    /** 当前电压，单位：V */
    private BigDecimal voltage;

    /** 当前功率，单位：kW */
    private BigDecimal powerKw;

    /** SOC 百分比 */
    private Integer soc;

    /** 已充电量，单位：度 */
    private BigDecimal electricityKwh;

    /** 订单总金额，单位：元 */
    private BigDecimal totalAmount;

    /** 服务费，单位：元 */
    private BigDecimal serviceFee;

    /** 电费，单位：元 */
    private BigDecimal electricityFee;

    /** 停车费，单位：元 */
    private BigDecimal parkingFee;

    /** 当前站点单度费用，单位：元/度 */
    private BigDecimal unitFee;

    /** 下单时冻结的电费单价，用于充电中的实时预估结算。 */
    private BigDecimal electricityFeeRate;

    /** 下单时冻结的服务费单价，用于充电中的实时预估结算。 */
    private BigDecimal serviceFeeRate;

    /** 下单时锁定的计费模式，前端据此显示元/度或元/时。 */
    private ChargingBillingMode billingMode;

    /** 电费的订单快照计费方式；旧订单为空时前端回退 billingMode。 */
    private ChargingBillingMode electricityFeeBillingMode;

    /** 服务费的订单快照计费方式；旧订单为空时前端回退 billingMode。 */
    private ChargingBillingMode serviceFeeBillingMode;

    /** 充电时长，单位：分钟 */
    private Integer durationMin;

    /** 订单状态：0待支付 1充电中 2已完成 3已取消 */
    private Integer orderStatus;

    /** 支付状态：0未支付 1已支付 2退款中 3已退款 */
    private Integer payStatus;

    /** 开始充电时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    /** 结束充电时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    /** 支付时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime payTime;

    /** 最新快照记录时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime snapshotTime;

    /** 订单创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    /** 用户评分，null 表示尚未评价。 */
    private Integer reviewScore;

    /** 用户评价内容。 */
    private String reviewContent;

    /** 是否已经提交过评价，供 App 决定展示入口或结果。 */
    private Boolean reviewed;
}
