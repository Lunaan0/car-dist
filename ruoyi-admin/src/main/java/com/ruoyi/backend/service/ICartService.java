package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.CartUpdateDTO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;

import java.util.List;

public interface ICartService {

    void add(CartAddDTO dto, Long userId);

    List<CartItemVo> list(Long userId);

    void update(CartUpdateDTO dto, Long userId);

    void remove(Long productId, Long userId);

    void toggleSelect(Long productId, Long userId);

    void selectAll(Boolean selected, Long userId);

    void clear(Long userId);

    CartSummaryVO summary(Long userId);
}
