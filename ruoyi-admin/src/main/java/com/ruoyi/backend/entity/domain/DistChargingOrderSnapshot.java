package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 充电订单实时快照表
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_charging_order_snapshot")
public class DistChargingOrderSnapshot implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单ID
     */
    private Long orderId;

    /**
     * 充电桩ID
     */
    private Long pileId;

    /**
     * 电压（V）
     */
    private BigDecimal voltage;

    /**
     * 电流（A）
     */
    private BigDecimal currentA;

    /**
     * 功率（kW）
     */
    private BigDecimal powerKw;

    /**
     * 累计电量（度）
     */
    private BigDecimal electricityKwh;

    /**
     * SOC百分比
     */
    private Integer soc;

    /**
     * 记录时间
     */
    private LocalDateTime recordTime;


}
