package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 门店配件库存变动流水。
 *
 * <p>订单类型流水同时保存订单及明细主键，用于保证订单重试、取消重试不会重复改变门店库存。</p>
 */
@Data
@Accessors(chain = true)
@TableName("dist_store_accessory_inventory_flow")
public class DistStoreAccessoryInventoryFlow implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long storeId;

    private Long accessoryId;

    private String accessoryName;

    private String flowType;

    private Integer changeQuantity;

    private Integer beforeStock;

    private Integer afterStock;

    private String reason;

    private String operatorName;

    private Long orderId;

    private Long orderItemId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
