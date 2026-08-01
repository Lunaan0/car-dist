package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import com.ruoyi.backend.enums.ChargingBillingMode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Date;

/**
 * App 充电历史订单列表项。
 *
 * <p>该 VO 保留订单金额、电量、时长、状态和时间等原始字段，前端负责追加单位、
 * 状态文案和时间展示格式；站点名称、桩编号属于列表展示必须的关联主数据。</p>
 */
@Data
public class AppChargingOrderHistoryVO {

    /** 下单时锁定的计费模式，前端可据此补充单位文案。 */
    private ChargingBillingMode billingMode;

    private ChargingBillingMode electricityFeeBillingMode;

    private ChargingBillingMode serviceFeeBillingMode;

    /** 订单ID */
    private Long id;

    /** 订单编号 */
    private String orderNo;

    /** 充电站ID */
    private Long stationId;

    /** 充电站名称 */
    private String stationName;

    /** 充电桩ID */
    private Long pileId;

    /** 充电桩编号 */
    private String pileNo;

    /** 充电桩展示名称 */
    private String pileName;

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

    /** 充电时长，单位：分钟 */
    private Integer durationMin;

    /** 充电电量，单位：度 */
    private BigDecimal electricityKwh;

    /** 订单总金额，单位：元 */
    private BigDecimal totalAmount;

    /** 是否已提交评价，用于历史列表决定展示“去评价”或不展示操作入口。 */
    private Boolean reviewed;

    /** 订单创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
