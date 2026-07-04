package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.PayStatus;
import com.ruoyi.backend.enums.PayWay;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 充电订单表
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_charging_order")
public class DistChargingOrder extends BaseEntity {


    /**
     * 订单ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单编号
     */
    private String orderNo;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 充电站ID
     */
    private Long stationId;

    /**
     * 充电桩ID
     */
    private Long pileId;

    /**
     * 开始充电时间
     */
    private LocalDateTime startTime;

    /**
     * 结束充电时间
     */
    private LocalDateTime endTime;

    /**
     * 充电时长（分钟）
     */
    private Integer durationMin;

    /**
     * 充电电量（度）
     */
    private BigDecimal electricityKwh;

    /**
     * 起始SOC
     */
    private Integer startSoc;

    /**
     * 结束SOC
     */
    private Integer endSoc;

    /**
     * 服务费
     */
    private BigDecimal serviceFee;

    /**
     * 电费
     */
    private BigDecimal electricityFee;

    /**
     * 停车费
     */
    private BigDecimal parkingFee;

    /**
     * 订单总金额（元）
     */
    private BigDecimal totalAmount;

    /**
     * 订单状态：0待支付 1充电中 2已完成 3已取消
     */
    private OrderStatus orderStatus;

    /**
     * 支付状态：0未支付 1已支付 2退款中 3已退款
     */
    private PayStatus payStatus;

    /**
     * 支付方式：0微信 1支付宝
     */
    private PayWay payWay;

    /**
     * 支付时间
     */
    private LocalDateTime payTime;

}
