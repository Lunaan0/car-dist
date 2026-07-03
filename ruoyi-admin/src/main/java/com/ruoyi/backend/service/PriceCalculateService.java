package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;

/**
 * @author Liuwl
 * @since 2026/6/30
 */
public interface PriceCalculateService {
    /**
     * 贷款口径算价
     */
    CalculatePriceVo calculate(CalculatePriceDto priceDto);

    /**
     * 全款口径算价
     */
    CalculatePriceVo calculateFullPayment(Long variantId);

    Long getMinMonthlyPaymentCents(Long totalPrice);
}
