package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "购物车商品项")
public class CartItemVo {

    @Schema(description = "商品 ID", example = "1001")
    private Long productId;

    @Schema(description = "商品名称", example = "原厂充电线")
    private String accessoryName;

    @Schema(description = "商品图片地址")
    private String accessoryImage;

    @Schema(description = "销售价格", example = "199.00")
    private BigDecimal price;

    @Schema(description = "市场价格", example = "259.00")
    private BigDecimal marketPrice;

    @Schema(description = "库存数量", example = "100")
    private Integer stock;

    @Schema(description = "购物车数量", example = "2")
    private Integer quantity;

    @Schema(description = "是否选中", example = "true")
    private Boolean selected;

    @Schema(description = "关联的待付款订单 ID；非空时该购物车项已锁定")
    private Long pendingOrderId;

    @Schema(description = "小计金额", example = "398.00")
    private BigDecimal subtotal;
}
