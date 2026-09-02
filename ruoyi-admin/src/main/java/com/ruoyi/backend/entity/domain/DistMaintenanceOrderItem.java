package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonIgnore;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 维保订单服务项明细
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_maintenance_order_item")
public class DistMaintenanceOrderItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单ID
     */
    private Long orderId;

    /**
     * 服务ID
     */
    private Long serviceId;

    /**
     * 服务名称快照
     */
    private String serviceName;

    /**
     * 服务描述快照
     */
    private String serviceDesc;

    /**
     * 单价
     */
    private BigDecimal price;

    /** 下单时冻结的维保直接成本（元）。 */
    @JsonIgnore
    private BigDecimal cost;

    /**
     * 数量
     */
    private Integer quantity;

    /**
     * 预计时长
     */
    private Integer estimatedDuration;

    /**
     * 小计
     */
    private BigDecimal subtotal;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;


}
