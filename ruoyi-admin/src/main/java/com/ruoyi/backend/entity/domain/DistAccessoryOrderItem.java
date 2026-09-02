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
 * 订单明细表
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_accessory_order_item")
public class DistAccessoryOrderItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单ID
     */
    private Long orderId;

    /**
     * 商品ID
     */
    private Long accessoryId;

    /**
     * 商品名称快照
     */
    private String accessoryName;

    /**
     * 商品图片快照
     */
    private String accessoryImage;

    /**
     * 商品分类名称快照（如"原厂配件"、"副厂替换"、"周边精品"），下单时从 CategoryType 枚举取值保存。
     */
    private String categoryName;

    /**
     * 下单时单价
     */
    private BigDecimal price;

    /** 下单时冻结的配件直接成本（元），不随商品成本调整回溯。 */
    @JsonIgnore
    private BigDecimal cost;

    /**
     * 购买数量
     */
    private Integer quantity;

    /**
     * 本次订单创建时实际扣减的门店库存数量。
     *
     * <p>门店库存不足不会阻断下单，因此该值可能小于购买数量。待付款订单取消时只能按该快照回补，
     * 不能按购买数量回补，否则会把从未存在的门店库存凭空增加。</p>
     */
    private Integer storeDeductedQuantity;

    /**
     * 小计金额
     */
    private BigDecimal totalAmount;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;


}
