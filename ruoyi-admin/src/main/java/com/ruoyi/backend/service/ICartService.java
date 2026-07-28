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

    /** 锁定本次待付款订单中的购物车项，避免重复结算或支付后误删新增商品。 */
    void lockForOrder(Long orderId, Long userId, List<CartItemVo> selectedItems);

    /** 取消或超时后释放订单锁定的购物车项，并恢复其结算选择状态。 */
    void releaseOrderItems(Long orderId, Long userId);

    /** 支付成功后移除订单锁定的购物车项。 */
    void removeOrderItems(Long orderId, Long userId);

    /** 返回当前购物车关联的待付款订单，用于重复点击结算时直接打开订单。 */
    Long getPendingOrderId(Long userId);

    CartSummaryVO summary(Long userId);
}
