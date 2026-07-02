package com.ruoyi.backend.entity.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class CartItemVo {

    private Long productId;
    private String accessoryName;
    private String accessoryImage;
    private BigDecimal price;
    private BigDecimal marketPrice;
    private Integer stock;
    private Integer quantity;
    private Boolean selected;
    private BigDecimal subtotal;
}
