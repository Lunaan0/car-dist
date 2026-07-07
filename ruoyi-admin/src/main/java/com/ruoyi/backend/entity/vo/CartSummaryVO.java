package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "购物车汇总信息")
public class CartSummaryVO {

    @Schema(description = "购物车商品总数量", example = "3")
    private Integer totalCount;

    @Schema(description = "已选中的商品数量", example = "2")
    private Integer selectedCount;

    @Schema(description = "已选商品总金额", example = "1999.00")
    private BigDecimal totalPrice;
}
