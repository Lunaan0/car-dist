package com.ruoyi.backend.service.domain.cart;

import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;

import java.math.BigDecimal;
import java.util.List;

/** 购物车汇总口径的唯一实现，供购物车服务和商城聚合接口共同使用。 */
public final class CartSummaryCalculator {
    private CartSummaryCalculator() {
    }

    public static CartSummaryVO calculate(List<CartItemVo> items) {
        int totalCount = 0;
        int selectedCount = 0;
        BigDecimal totalPrice = BigDecimal.ZERO;
        for (CartItemVo item : items) {
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            totalCount += quantity;
            if (Boolean.TRUE.equals(item.getSelected())) {
                selectedCount += quantity;
                totalPrice = totalPrice.add(item.getSubtotal() == null ? BigDecimal.ZERO : item.getSubtotal());
            }
        }
        CartSummaryVO summary = new CartSummaryVO();
        summary.setTotalCount(totalCount);
        summary.setSelectedCount(selectedCount);
        summary.setTotalPrice(totalPrice);
        return summary;
    }
}
