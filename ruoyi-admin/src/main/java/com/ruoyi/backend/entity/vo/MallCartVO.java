package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Collections;
import java.util.List;

/**
 * App 商城购物车视图。
 * 购物车页面通常会同时展示商品明细和底部汇总，这里统一封装后便于前端直接渲染。
 */
@Data
@Schema(description = "App 商城购物车")
public class MallCartVO {

    @Schema(description = "购物车商品列表")
    private List<CartItemVo> items = Collections.emptyList();

    @Schema(description = "购物车汇总信息")
    private CartSummaryVO summary;
}
