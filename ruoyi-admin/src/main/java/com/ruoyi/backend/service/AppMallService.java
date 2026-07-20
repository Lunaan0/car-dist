package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.vo.AppAccessoryOrderVO;
import com.ruoyi.backend.entity.vo.MallAccessoryPageVO;
import com.ruoyi.backend.entity.vo.MallAccessoryVo;
import com.ruoyi.backend.entity.vo.MallCartVO;

import java.util.List;

/**
 * App 商城配件服务。
 * 统一收口配件商城的查询和购物车入口，避免控制层直接拼装商城业务逻辑。
 */
public interface AppMallService {

    /**
     * 查询 App 商城已上架配件分页列表。
     *
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @param accessoryName 配件名称模糊查询条件
     * @param categoryType 配件分类编码
     * @return App 商城分页结果
     */
    MallAccessoryPageVO list(Integer pageNum, Integer pageSize, String accessoryName, Integer categoryType);

    /**
     * 查询 App 商城配件详情。
     *
     * @param id 配件商品 ID
     * @return 已上架配件详情
     */
    MallAccessoryVo detail(Long id);

    /**
     * 将配件商品加入 App 商城购物车。
     *
     * @param dto 加购请求
     * @param userId App 用户 ID
     */
    void addToCart(CartAddDTO dto, Long userId);

    /**
     * 将购物车中指定配件商品的数量减一。
     * 当商品原数量为 1 时，本次操作会直接将该商品移出购物车。
     *
     * @param productId 配件商品 ID
     * @param userId App 用户 ID
     */
    void decreaseCartItem(Long productId, Long userId);

    /**
     * 从 App 商城购物车移除指定商品。
     * <p>
     * 该操作与“数量减一”分开，前者用于用户明确放弃该商品，
     * 无论当前数量是多少都直接移除；后者仅用于商品数量步进调整。
     * </p>
     *
     * @param productId 配件商品 ID
     * @param userId App 用户 ID
     */
    void removeCartItem(Long productId, Long userId);

    /**
     * 将当前用户购物车内已选中的配件创建为一笔待付款订单。
     *
     * @param userId App 用户 ID
     * @return 已创建的配件订单
     */
    DistAccessoryOrder checkout(Long userId);

    DistAccessoryOrder checkout(Long userId, Long storeId);

    /**
     * 查询 App 商城购物车页面数据。
     *
     * @param userId App 用户 ID
     * @return 购物车商品列表和汇总信息
     */
    MallCartVO cart(Long userId);

    /**
     * 查询当前 App 用户的配件订单，订单明细使用下单时保存的商品快照。
     *
     * @param userId App 用户 ID
     * @return 按创建时间倒序排列的订单
     */
    List<AppAccessoryOrderVO> listOrders(Long userId);

    /**
     * 查询当前 App 用户的指定配件订单，禁止跨用户读取订单详情。
     *
     * @param orderId 配件订单 ID
     * @param userId App 用户 ID
     * @return 配件订单详情
     */
    AppAccessoryOrderVO getOrder(Long orderId, Long userId);
}
