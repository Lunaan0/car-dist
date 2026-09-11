package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;

import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.PayStatus;
import com.ruoyi.backend.enums.PayWay;
import com.ruoyi.backend.enums.ChargingBillingMode;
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
     * OCPP 设备交易是否仍处于活跃状态。该字段与订单“充电中”状态分离：订单需要由 App 结算，
     * 但只有设备已经完成 StopTransaction 后才允许结算，避免应用重启丢失内存状态后提前释放订单。
     * 历史订单为空时保留旧逻辑兼容，由首次 OCPP 报文补齐状态。
     */
    private Boolean deviceTransactionActive;

    /**
     * 下单时锁定的计费模式。
     *
     * <p>站点配置可以在订单进行中修改，订单必须仍按创建时的模式和单价结算，不能在结束时重新读取站点配置。</p>
     */
    private ChargingBillingMode billingMode;

    /** 下单时锁定的电费计费方式；历史订单为空时回退到 billingMode。 */
    private ChargingBillingMode electricityFeeBillingMode;

    /** 下单时锁定的服务费计费方式；历史订单为空时回退到 billingMode。 */
    private ChargingBillingMode serviceFeeBillingMode;

    /** 下单时锁定的服务费单价，单位由 billingMode 决定。 */
    private BigDecimal serviceFeeRate;

    /** 下单时锁定的电费单价，单位由 billingMode 决定。 */
    private BigDecimal electricityFeeRate;

    /** 下单时冻结的电费直接成本单价。 */
    @JsonIgnore
    private BigDecimal electricityCostRate;
    /** 下单时冻结的服务费直接成本单价。 */
    @JsonIgnore
    private BigDecimal serviceCostRate;
    /** 下单时冻结的停车费直接成本单价。 */
    @JsonIgnore
    private BigDecimal parkingCostRate;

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

    /** 用户评分，1 至 5 分；为空表示尚未评价。 */
    private Integer reviewScore;

    /** 用户评价内容。 */
    private String reviewContent;

    /** 提交评价的时间。 */
    private LocalDateTime reviewTime;

    /** App 评价删除标记：0 表示评价可见，1 表示评价已从 App 侧移除。 */
    private String reviewDeleted;

    /** 后台评价中心隐藏标记：0 表示显示，1 表示仅从后台评价中心隐藏。 */
    private String adminReviewDeleted;

    /**
     * 逻辑删除标记：0 表示正常，2 表示已删除。订单记录保留用于对账，不执行物理删除。
     */
    @TableLogic(value = "0", delval = "2")
    private String delFlag;

    /** 后台订单中心隐藏标志：0显示，1隐藏；不影响用户端订单和分佣。 */
    private String adminDeleted;

}
