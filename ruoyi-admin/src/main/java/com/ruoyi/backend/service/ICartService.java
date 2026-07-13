package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.CartUpdateDTO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;

import java.util.List;

/**
 * App 商城购物车服务。
 *
 * <p>购物车仅保存当前用户的选购意图，价格、库存和促销资格均应在结算/下单时重新校验。
 * 所有读写操作必须以当前用户主键为数据隔离条件，不能仅凭商品主键修改购物车项。</p>
 */
public interface ICartService {

    void add(CartAddDTO dto, Long userId);

    List<CartItemVo> list(Long userId);

    void update(CartUpdateDTO dto, Long userId);

    void decrease(Long productId, Long userId);

    void remove(Long productId, Long userId);

    void toggleSelect(Long productId, Long userId);

    void selectAll(Boolean selected, Long userId);

    void clear(Long userId);

    CartSummaryVO summary(Long userId);
}
