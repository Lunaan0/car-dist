package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.entity.vo.AppAccessoryOrderVO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;
import com.ruoyi.backend.entity.vo.MallAccessoryPageVO;
import com.ruoyi.backend.entity.vo.MallAccessoryVo;
import com.ruoyi.backend.entity.vo.MallCartVO;
import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAccessoryMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.service.AppMallService;
import com.ruoyi.backend.service.ICartService;
import com.ruoyi.backend.service.IDistAccessoryService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * App 商城服务实现。
 * 这里集中处理 App 端配件商城的展示口径和购物车入口，避免控制器直接依赖多个底层服务拼装数据。
 */
@Service
@RequiredArgsConstructor
public class AppMallServiceImpl implements AppMallService {

    private final IDistAccessoryService distAccessoryService;
    private final ICartService cartService;
    private final DistAccessoryMapper accessoryMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistAccessoryOrderItemMapper accessoryOrderItemMapper;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;

    @Override
    public MallAccessoryPageVO list(Integer pageNum, Integer pageSize, String accessoryName, Integer categoryType) {
        DistAccessoryPageDTO pageDTO = new DistAccessoryPageDTO();
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setAccessoryName(accessoryName);
        // App 商城列表只展示已上架商品，状态口径统一固定为上架。
        pageDTO.setStatus("0");
        if (categoryType != null) {
            pageDTO.setCategoryType(CategoryType.getByCode(categoryType));
        }

        IPage<DistAccessory> result = distAccessoryService.listPage(pageDTO);
        List<MallAccessoryVo> records = result.getRecords().stream()
                .map(this::toVo)
                .collect(Collectors.toList());

        MallAccessoryPageVO data = new MallAccessoryPageVO();
        data.setTotal(result.getTotal());
        data.setPages(result.getPages());
        data.setCurrent(result.getCurrent());
        data.setSize(result.getSize());
        data.setRecords(records);
        return data;
    }

    @Override
    public MallAccessoryVo detail(Long id) {
        DistAccessory accessory = distAccessoryService.getById(id);
        if (!isOnShelf(accessory)) {
            throw new ServiceException("商品不存在或已下架");
        }
        return toVo(accessory);
    }

    @Override
    public void addToCart(CartAddDTO dto, Long userId) {
        cartService.add(dto, userId);
    }

    @Override
    public void decreaseCartItem(Long productId, Long userId) {
        cartService.decrease(productId, userId);
    }

    @Override
    public void removeCartItem(Long productId, Long userId) {
        cartService.remove(productId, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistAccessoryOrder checkout(Long userId) {
        return checkout(userId, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistAccessoryOrder checkout(Long userId, Long selectedStoreId) {
        DistUser buyer = distUserService.getById(userId);
        Long storeId = resolveCheckoutStoreId(buyer, selectedStoreId);
        Long salesmanId = resolveCheckoutSalesmanId(buyer, storeId);
        List<CartItemVo> selectedItems = cartService.list(userId).stream()
                .filter(item -> Boolean.TRUE.equals(item.getSelected()))
                .collect(Collectors.toList());
        if (selectedItems.isEmpty()) {
            throw new ServiceException("请先选择需要结算的商品");
        }

        DistAccessoryOrder order = new DistAccessoryOrder();
        order.setOrderNo(buildOrderNo(userId));
        order.setUserId(userId);
        order.setStoreId(storeId);
        // 订单创建时固化负责人；后续推荐关系变更不应影响已下单订单的处理归属。
        order.setSalesmanId(salesmanId);
        order.setOrderStatus(0);
        order.setPayType(0);
        order.setTotalAmount(BigDecimal.ZERO);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setPayAmount(BigDecimal.ZERO);
        order.setCreateTime(new Date());
        accessoryOrderMapper.insert(order);

        BigDecimal totalAmount = BigDecimal.ZERO;
        for (CartItemVo cartItem : selectedItems) {
            // 价格和库存以结算瞬间的商品数据为准，不能信任购物车中可能已过期的展示快照。
            DistAccessory accessory = accessoryMapper.selectById(cartItem.getProductId());
            if (!isOnShelf(accessory) || cartItem.getQuantity() == null || cartItem.getQuantity() < 1) {
                throw new ServiceException("商品已下架或数量无效，请刷新购物车后重试");
            }
            if (accessoryMapper.decreaseStock(accessory.getId(), cartItem.getQuantity()) != 1) {
                throw new ServiceException("商品库存不足，请刷新购物车后重试");
            }

            BigDecimal price = accessory.getPrice() == null ? BigDecimal.ZERO : accessory.getPrice();
            DistAccessoryOrderItem orderItem = new DistAccessoryOrderItem();
            orderItem.setOrderId(order.getId());
            orderItem.setAccessoryId(accessory.getId());
            orderItem.setAccessoryName(accessory.getAccessoryName());
            orderItem.setAccessoryImage(accessory.getAccessoryImage());
            orderItem.setPrice(price);
            orderItem.setQuantity(cartItem.getQuantity());
            BigDecimal itemTotalAmount = price.multiply(BigDecimal.valueOf(cartItem.getQuantity()));
            orderItem.setTotalAmount(itemTotalAmount);
            accessoryOrderItemMapper.insert(orderItem);
            totalAmount = totalAmount.add(itemTotalAmount);
        }

        // 订单总额必须根据本次锁定的商品单价回填，不能沿用购物车展示期间可能变化的金额。
        order.setTotalAmount(totalAmount);
        order.setPayAmount(totalAmount);
        accessoryOrderMapper.updateById(order);

        // 数据库订单提交成功后才移除已结算商品；未选中的购物车商品必须保留。
        selectedItems.forEach(item -> cartService.remove(item.getProductId(), userId));
        return order;
    }

    @Override
    public MallCartVO cart(Long userId) {
        List<CartItemVo> items = cartService.list(userId);

        MallCartVO cart = new MallCartVO();
        cart.setItems(items);
        cart.setSummary(buildSummary(items));
        return cart;
    }

    @Override
    public List<AppAccessoryOrderVO> listOrders(Long userId) {
        List<DistAccessoryOrder> orders = accessoryOrderMapper.selectList(
                new LambdaQueryWrapper<DistAccessoryOrder>()
                        .eq(DistAccessoryOrder::getUserId, userId)
                        .orderByDesc(DistAccessoryOrder::getCreateTime)
                        .orderByDesc(DistAccessoryOrder::getId));
        if (orders.isEmpty()) {
            return Collections.emptyList();
        }

        // 一次性加载全部商品快照，避免订单列表按行查询明细造成 N+1 数据库访问。
        List<Long> orderIds = orders.stream().map(DistAccessoryOrder::getId).collect(Collectors.toList());
        Map<Long, List<DistAccessoryOrderItem>> itemMap = accessoryOrderItemMapper.selectList(
                        new LambdaQueryWrapper<DistAccessoryOrderItem>()
                                .in(DistAccessoryOrderItem::getOrderId, orderIds)
                                .orderByAsc(DistAccessoryOrderItem::getId))
                .stream()
                .collect(Collectors.groupingBy(DistAccessoryOrderItem::getOrderId));
        return orders.stream()
                .map(order -> toOrderVo(order, itemMap.getOrDefault(order.getId(), Collections.emptyList())))
                .collect(Collectors.toList());
    }

    @Override
    public AppAccessoryOrderVO getOrder(Long orderId, Long userId) {
        DistAccessoryOrder order = accessoryOrderMapper.selectOne(
                new LambdaQueryWrapper<DistAccessoryOrder>()
                        .eq(DistAccessoryOrder::getId, orderId)
                        .eq(DistAccessoryOrder::getUserId, userId));
        if (order == null) {
            throw new ServiceException("配件订单不存在");
        }
        List<DistAccessoryOrderItem> items = accessoryOrderItemMapper.selectList(
                new LambdaQueryWrapper<DistAccessoryOrderItem>()
                        .eq(DistAccessoryOrderItem::getOrderId, orderId)
                        .orderByAsc(DistAccessoryOrderItem::getId));
        return toOrderVo(order, items);
    }

    private boolean isOnShelf(DistAccessory accessory) {
        return accessory != null && "0".equals(accessory.getStatus());
    }

    private AppAccessoryOrderVO toOrderVo(DistAccessoryOrder order, List<DistAccessoryOrderItem> items) {
        AppAccessoryOrderVO vo = new AppAccessoryOrderVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setOrderStatus(order.getOrderStatus());
        vo.setPayType(order.getPayType());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setDiscountAmount(order.getDiscountAmount());
        vo.setPayAmount(order.getPayAmount());
        vo.setReceiverName(order.getReceiverName());
        vo.setReceiverPhone(order.getReceiverPhone());
        vo.setReceiverAddress(order.getReceiverAddress());
        vo.setCreateTime(order.getCreateTime());
        vo.setItems(items);
        return vo;
    }

    /** 在订单创建时锁定门店，保证后续门店业务员查询不会依赖可变的用户关系。 */
    private Long resolveCheckoutStoreId(DistUser buyer, Long selectedStoreId) {
        if (buyer == null) {
            throw new ServiceException("当前用户不存在，无法创建配件订单");
        }
        Long boundStoreId = buyer.getStoreId();
        if (boundStoreId != null && selectedStoreId != null && !boundStoreId.equals(selectedStoreId)) {
            throw new ServiceException("当前用户仅能在绑定门店下单");
        }
        Long storeId = boundStoreId != null ? boundStoreId : selectedStoreId;
        if (storeId == null) {
            throw new ServiceException("请选择下单门店");
        }
        DistStore store = distStoreService.getById(storeId);
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("下单门店不存在或已停用");
        }
        return storeId;
    }

    /**
     * 仅当客户的推荐人是当前下单门店的有效业务员时，才将配件订单归属给该业务员。
     *
     * <p>不能仅凭推荐人 ID 直接赋值：推荐人可能是其他角色、已停用，或已不属于
     * 本次下单门店。无法确认归属时保留为空，避免把订单错误暴露给无关业务员。</p>
     */
    private Long resolveCheckoutSalesmanId(DistUser buyer, Long storeId) {
        if (buyer == null || buyer.getReferrerId() == null || storeId == null) {
            return null;
        }
        DistUser salesman = distUserService.getById(buyer.getReferrerId());
        if (salesman == null || salesman.getRoleType() != DistUserRoleType.SALESMAN
            || Boolean.TRUE.equals(salesman.getStatus()) || !storeId.equals(salesman.getStoreId())) {
            return null;
        }
        return salesman.getId();
    }

    private String buildOrderNo(Long userId) {
        return "AO" + DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").format(LocalDateTime.now()) + userId;
    }

    /**
     * 将后台配件实体转换成 App 商城展示 VO。
     * 这里保留原始字段值，只做字段搬运和枚举名称补充，不做价格文案拼接。
     */
    private MallAccessoryVo toVo(DistAccessory entity) {
        MallAccessoryVo vo = new MallAccessoryVo();
        vo.setId(entity.getId());
        vo.setCategoryType(entity.getCategoryType() != null ? entity.getCategoryType().getCode() : null);
        vo.setCategoryTypeName(entity.getCategoryType() != null ? entity.getCategoryType().getName() : null);
        vo.setAccessoryName(entity.getAccessoryName());
        vo.setAccessoryImage(entity.getAccessoryImage());
        vo.setApplicableModel(entity.getApplicableModel());
        vo.setSpecification(entity.getSpecification());
        vo.setWarrantyDesc(entity.getWarrantyDesc());
        vo.setPrice(entity.getPrice());
        vo.setMarketPrice(entity.getMarketPrice());
        vo.setStock(entity.getStock());
        vo.setUnit(entity.getUnit());
        vo.setTags(entity.getTags());
        return vo;
    }

    /**
     * 购物车页面需要同时返回商品明细和底部结算汇总。
     * 这里直接基于已查询出的明细计算，避免同一请求重复读取购物车数据。
     */
    private CartSummaryVO buildSummary(List<CartItemVo> items) {
        int totalCount = 0;
        int selectedCount = 0;
        BigDecimal totalPrice = BigDecimal.ZERO;

        for (CartItemVo item : items) {
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            totalCount += quantity;
            if (Boolean.TRUE.equals(item.getSelected())) {
                selectedCount += quantity;
                if (item.getSubtotal() != null) {
                    totalPrice = totalPrice.add(item.getSubtotal());
                }
            }
        }

        CartSummaryVO summary = new CartSummaryVO();
        summary.setTotalCount(totalCount);
        summary.setSelectedCount(selectedCount);
        summary.setTotalPrice(totalPrice);
        return summary;
    }
}
