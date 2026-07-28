package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 服务订单中心展示的配件明细快照。
 *
 * <p>只用于配件订单详情页，直接使用下单时写入订单明细表的快照，避免商品后续编辑影响历史订单展示。</p>
 */
@Data
public class ServiceOrderItemVO {
    private String accessoryName;
    private String accessoryImage;
    private String categoryName;
    private BigDecimal price;
    private Integer quantity;
    private BigDecimal totalAmount;
}
