package com.ruoyi.system.service;

import com.ruoyi.system.domain.dto.CalculatePriceDto;
import com.ruoyi.system.domain.vo.CalculatePriceVo;

/**
 * @author Liuwl
 * @since 2026/6/30
 */
public interface PriceCalculateService {
    /**
     * 智能算价
     * @return 首付、月供、落地价等
     */
    CalculatePriceVo calculate(CalculatePriceDto priceDto);

}
