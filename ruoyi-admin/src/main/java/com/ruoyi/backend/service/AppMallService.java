package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.entity.vo.AppAccessoryOrderVO;
import com.ruoyi.backend.entity.vo.AppAccessoryOrderPageVO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;
import com.ruoyi.backend.entity.vo.MallAccessoryPageVO;
import com.ruoyi.backend.entity.vo.MallAccessoryVo;
import com.ruoyi.backend.entity.vo.MallCartVO;
import com.ruoyi.backend.enums.AccessoryOrderStatus;
import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.backend.infrastructure.storage.AccessoryImageStorageService;
import com.ruoyi.backend.mapper.DistAccessoryMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.service.domain.cart.CartSummaryCalculator;
import com.ruoyi.backend.service.IDistAccessoryService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.core.redis.RedisCache;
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
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * App 商城服务。
 * 这里集中处理 App 端配件商城的展示口径和购物车入口，避免控制器直接依赖多个底层服务拼装数据。
 */
@Service
@RequiredArgsConstructor
public class AppMallService {

    private static final int PAYMENT_EXPIRE_MINUTES = 15;
    private static final int CHECKOUT_LOCK_SECONDS = 60;
    private static final String CHECKOUT_LOCK_KEY_PREFIX = "accessory:checkout:user:";
    private static final String TIMEOUT_CANCEL_REASON = "支付超时自动取消";

    private final IDistAccessoryService distAccessoryService;
    private final ICartService cartService;
    private final DistAccessoryMapper accessoryMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistAccessoryOrderItemMapper accessoryOrderItemMapper;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final DistBusinessAttributionSnapshotService attributionSnapshotService;
    private final StoreAccessoryInventoryService storeAccessoryInventoryService;
    private final RedisCache redisCache;
    private final AccessoryImageStorageService accessoryImageStorageService;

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

    public MallAccessoryVo detail(Long id) {
        DistAccessory accessory = distAccessoryService.getById(id);
        if (!isOnShelf(accessory)) {
            throw new ServiceException("商品不存在或已下架");
        }
        return toVo(accessory);
    }

    @Transactional(rollbackFor = Exception.class)
    public DistAccessoryOrder checkout(Long userId) {
        return checkout(userId, null, "STORE_INSTALL", null);
    }

    @Transactional(rollbackFor = Exception.class)
    public DistAccessoryOrder checkout(Long userId, Long selectedStoreId) {
        return checkout(userId, selectedStoreId, "STORE_INSTALL", null);
    }

    @Transactional(rollbackFor = Exception.class)
    public DistAccessoryOrder checkout(Long userId, Long selectedStoreId, String installationMethod, String serviceAddress) {
        String lockKey = CHECKOUT_LOCK_KEY_PREFIX + userId;
        String lockToken = UUID.randomUUID().toString();
        if (!redisCache.setCacheObjectIfAbsent(lockKey, lockToken, CHECKOUT_LOCK_SECONDS, TimeUnit.SECONDS)) {
            throw new ServiceException("结算请求正在处理中，请勿重复提交");
        }
        try {
            return doCheckout(userId, selectedStoreId, installationMethod, serviceAddress);
        } finally {
            // 只删除当前请求持有的令牌，避免锁超时后被新请求占用时误删新锁。
            redisCache.deleteObjectIfValueMatches(lockKey, lockToken);
        }
    }

    private DistAccessoryOrder doCheckout(Long userId, Long selectedStoreId, String installationMethod, String serviceAddress) {
        DistAccessoryOrder lockedOrder = findLockedPendingOrder(userId);
        if (lockedOrder != null) {
            return lockedOrder;
        }
        DistUser buyer = distUserService.getById(userId);
        // 配件商城只要求车主存在未取消的购车订单；历史订单没有业务员时不能阻断用户购买配件。
        attributionSnapshotService.requireOwnerCarOrder(userId);
        OwnerSalesmanAttributionService.ResolvedAttribution attribution =
            attributionSnapshotService.findOwnerSalesmanAttribution(userId);
        Long storeId = resolveCheckoutStoreId(buyer, selectedStoreId);
        DistStore store = distStoreService.getById(storeId);
        String normalizedInstallationMethod = resolveInstallationMethod(installationMethod);
        String resolvedAddress = resolveInstallationAddress(normalizedInstallationMethod, serviceAddress, store);
        // 业务员归属是可选的订单补充信息。能解析则冻结负责人，解析不到时保持为空，
        // 由收益快照的空归属兼容逻辑处理，不能影响配件订单主流程。
        Long salesmanId = attribution == null ? null : attribution.salesmanUserId();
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
        // 当前配件订单按选中门店自提，订单创建时冻结下单人的联系方式及门店地址；后续资料或门店信息变更不影响历史订单详情。
        order.setReceiverName(resolveReceiverName(buyer));
        order.setReceiverPhone(buyer.getPhone());
        order.setReceiverAddress(resolvedAddress);
        order.setInstallationMethod(normalizedInstallationMethod);
        // 订单创建时固化负责人；后续推荐关系变更不应影响已下单订单的处理归属。
        order.setSalesmanId(salesmanId);
        order.setOrderStatus(AccessoryOrderStatus.WAIT_PAY.getCode());
        order.setPayType(0);
        order.setTotalAmount(BigDecimal.ZERO);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setPayAmount(BigDecimal.ZERO);
        order.setPaymentExpireTime(LocalDateTime.now().plusMinutes(PAYMENT_EXPIRE_MINUTES));
        order.setCreateTime(new Date());
        accessoryOrderMapper.insert(order);

        // 购物车可能包含多种商品。商品主表必须在结算时一次性读取，既保证价格、状态取自当前数据库，
        // 又避免购物车条目增多时按条目 selectById 形成 N+1 查询；库存扣减仍在下方逐项原子执行。
        Map<Long, DistAccessory> accessoriesById = loadCheckoutAccessories(selectedItems);
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (CartItemVo cartItem : selectedItems) {
            // 价格和库存以结算瞬间的商品数据为准，不能信任购物车中可能已过期的展示快照。
            DistAccessory accessory = accessoriesById.get(cartItem.getProductId());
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
            orderItem.setAccessoryImage(accessoryImageStorageService.normalizeForStorage(accessory.getAccessoryImage()));
            // 保存分类名称快照，前端配件订单详情页直接展示，无需再关联查询配件主表
            orderItem.setCategoryName(accessory.getCategoryType() != null ? accessory.getCategoryType().getName() : null);
            orderItem.setPrice(price);
            // 成本写入订单明细快照；字段被 JsonIgnore 标记，不会泄露到用户端响应。
            orderItem.setCost(accessory.getCost());
            orderItem.setQuantity(cartItem.getQuantity());
            BigDecimal itemTotalAmount = price.multiply(BigDecimal.valueOf(cartItem.getQuantity()));
            orderItem.setTotalAmount(itemTotalAmount);
            accessoryOrderItemMapper.insert(orderItem);
            // 总部库存已在前面完成原子校验和扣减。门店库存只是本店台账，库存不足时最多扣到0，
            // 不能反向阻断下单；实际扣减数必须写入明细，取消订单时据此精确回补。
            int storeDeductedQuantity = storeAccessoryInventoryService.deductForOrder(storeId, orderItem);
            orderItem.setStoreDeductedQuantity(storeDeductedQuantity);
            if (accessoryOrderItemMapper.updateById(orderItem) != 1) {
                throw new ServiceException("订单商品门店库存快照保存失败");
            }
            totalAmount = totalAmount.add(itemTotalAmount);
        }

        // 订单总额必须根据本次锁定的商品单价回填，不能沿用购物车展示期间可能变化的金额。
        order.setTotalAmount(totalAmount);
        order.setPayAmount(totalAmount);
        accessoryOrderMapper.updateById(order);

        // 待付款订单保留原购物车商品并锁定它们。取消时解锁、支付成功才删除，
        // 这样用户不会因误触结算而丢失商品，也不能重复创建同一笔待付款订单。
        cartService.lockForOrder(order.getId(), userId, selectedItems);
        attributionSnapshotService.captureOwnerAttribution(
            "accessory", "accessory_order_commission", order.getId(), order.getOrderNo(),
            userId, attribution, storeId
        );
        return order;
    }

    /**
     * 批量读取本次结算涉及的商品。
     *
     * <p>商品 ID 为空或查询不到时不在此处提前抛出，而是让结算循环按原有的“商品已下架或数量无效”
     * 统一提示处理，保证接口对历史异常购物车数据的行为不变。</p>
     */
    private Map<Long, DistAccessory> loadCheckoutAccessories(List<CartItemVo> selectedItems) {
        List<Long> productIds = selectedItems.stream()
            .map(CartItemVo::getProductId)
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
        if (productIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return accessoryMapper.selectList(new LambdaQueryWrapper<DistAccessory>()
                .in(DistAccessory::getId, productIds))
            .stream()
            .filter(Objects::nonNull)
            .filter(accessory -> accessory.getId() != null)
            .collect(Collectors.toMap(DistAccessory::getId, accessory -> accessory, (left, right) -> left));
    }

    public MallCartVO cart(Long userId) {
        List<CartItemVo> items = cartService.list(userId);

        MallCartVO cart = new MallCartVO();
        cart.setItems(items);
        cart.setSummary(CartSummaryCalculator.calculate(items));
        return cart;
    }

    public AppAccessoryOrderPageVO listOrders(Long userId, Integer orderStatus, Integer pageNum, Integer pageSize) {
        if (orderStatus != null && AccessoryOrderStatus.fromCode(orderStatus) == null) {
            throw new ServiceException("订单状态参数不合法");
        }
        int safePageNum = pageNum == null ? 1 : Math.max(1, pageNum);
        int safePageSize = pageSize == null ? 20 : Math.min(50, Math.max(1, pageSize));
        IPage<DistAccessoryOrder> page = accessoryOrderMapper.selectPage(new Page<>(safePageNum, safePageSize),
                new LambdaQueryWrapper<DistAccessoryOrder>()
                        .eq(DistAccessoryOrder::getUserId, userId)
                        .eq(orderStatus != null, DistAccessoryOrder::getOrderStatus, orderStatus)
                        .orderByDesc(DistAccessoryOrder::getCreateTime)
                        .orderByDesc(DistAccessoryOrder::getId));
        List<DistAccessoryOrder> orders = page.getRecords();
        List<Long> orderIds = orders.stream().map(DistAccessoryOrder::getId).collect(Collectors.toList());
        Map<Long, List<DistAccessoryOrderItem>> itemMap = orderIds.isEmpty() ? Collections.emptyMap()
                : accessoryOrderItemMapper.selectList(
                                new LambdaQueryWrapper<DistAccessoryOrderItem>()
                                        .in(DistAccessoryOrderItem::getOrderId, orderIds)
                                        .orderByAsc(DistAccessoryOrderItem::getId))
                        .stream()
                        .collect(Collectors.groupingBy(DistAccessoryOrderItem::getOrderId));

        AppAccessoryOrderPageVO result = new AppAccessoryOrderPageVO();
        result.setTotal(page.getTotal());
        result.setPages(page.getPages());
        result.setCurrent(page.getCurrent());
        result.setSize(page.getSize());
        result.setRecords(orders.stream()
                .map(order -> toOrderVo(order, itemMap.getOrDefault(order.getId(), Collections.emptyList())))
                .collect(Collectors.toList()));
        return result;
    }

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

    /**
     * 车主只能取消自己的待付款订单。订单创建时已经扣减库存，因此状态变更成功后必须按订单快照归还库存；
     * 整个过程在同一事务内执行，任何商品不存在或回滚失败都会撤销取消状态。
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long orderId, Long userId, String reason) {
        cancelPendingOrder(orderId, userId, reason.trim());
    }

    /** 由每分钟任务和读接口兜底调用，避免任务短暂不可用时超时订单仍可支付。 */
    @Transactional(rollbackFor = Exception.class)
    public int expirePendingOrders() {
        List<DistAccessoryOrder> expiredOrders = accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.WAIT_PAY.getCode())
                .le(DistAccessoryOrder::getPaymentExpireTime, LocalDateTime.now()));
        int expired = 0;
        for (DistAccessoryOrder order : expiredOrders) {
            if (cancelPendingOrder(order.getId(), order.getUserId(), TIMEOUT_CANCEL_REASON)) expired++;
        }
        return expired;
    }

    private boolean cancelPendingOrder(Long orderId, Long userId, String reason) {
        int updated = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getId, orderId)
                .eq(DistAccessoryOrder::getUserId, userId)
                .eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.WAIT_PAY.getCode())
                .set(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.CANCELED.getCode())
                .set(DistAccessoryOrder::getCanceledAt, LocalDateTime.now())
                .set(DistAccessoryOrder::getCancelReason, reason));
        if (updated != 1) {
            if (TIMEOUT_CANCEL_REASON.equals(reason)) return false;
            throw new ServiceException("订单不存在或当前状态不可取消");
        }
        DistAccessoryOrder canceledOrder = accessoryOrderMapper.selectById(orderId);
        if (canceledOrder == null) {
            throw new ServiceException("订单不存在，无法归还库存");
        }
        List<DistAccessoryOrderItem> items = accessoryOrderItemMapper.selectList(
            new LambdaQueryWrapper<DistAccessoryOrderItem>().eq(DistAccessoryOrderItem::getOrderId, orderId));
        for (DistAccessoryOrderItem item : items) {
            if (item.getAccessoryId() == null || item.getQuantity() == null || item.getQuantity() < 1
                    || accessoryMapper.increaseStock(item.getAccessoryId(), item.getQuantity()) != 1) {
                throw new ServiceException("订单商品不存在，无法归还库存");
            }
            storeAccessoryInventoryService.restoreForCanceledOrder(canceledOrder.getStoreId(), item);
        }
        cartService.releaseOrderItems(orderId, userId);
        return true;
    }

    /**
     * 同一购物车存在锁定项时，重复点击结算必须回到原待付款订单，而不是再次扣减库存。
     * 若锁定订单已取消、已支付或已过期，同时修复 Redis 购物车锁，避免遗留项无法继续结算。
     */
    private DistAccessoryOrder findLockedPendingOrder(Long userId) {
        Long orderId = cartService.getPendingOrderId(userId);
        if (orderId == null) {
            return null;
        }
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getUserId(), userId)) {
            cartService.releaseOrderItems(orderId, userId);
            return null;
        }
        if (AccessoryOrderStatus.WAIT_PAY.getCode().equals(order.getOrderStatus())) {
            if (order.getPaymentExpireTime() == null || order.getPaymentExpireTime().isAfter(LocalDateTime.now())) {
                return order;
            }
            cancelPendingOrder(orderId, userId, TIMEOUT_CANCEL_REASON);
            return null;
        }
        if (AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())) {
            cartService.releaseOrderItems(orderId, userId);
        } else {
            cartService.removeOrderItems(orderId, userId);
        }
        return null;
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
        vo.setInstallationMethod(order.getInstallationMethod());
        vo.setPaymentExpireTime(order.getPaymentExpireTime());
        vo.setCanceledAt(order.getCanceledAt());
        vo.setCancelReason(order.getCancelReason());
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
     * 订单需要保存可读的取货人快照。实名信息缺失时退回登录名，避免详情页仅因资料尚未完善而展示为空。
     */
    private String resolveReceiverName(DistUser buyer) {
        if (buyer == null) {
            return null;
        }
        if (buyer.getRealName() != null && !buyer.getRealName().trim().isEmpty()) {
            return buyer.getRealName();
        }
        return buyer.getUsername();
    }

    private String resolveInstallationMethod(String installationMethod) {
        if ("STORE_INSTALL".equals(installationMethod) || "HOME_INSTALL".equals(installationMethod)) {
            return installationMethod;
        }
        throw new ServiceException("请选择安装方式");
    }

    /**
     * 到店安装使用下单门店地址，上门安装必须由用户明确填写服务地址；两种场景都在订单中冻结地址快照。
     */
    private String resolveInstallationAddress(String installationMethod, String serviceAddress, DistStore store) {
        if ("STORE_INSTALL".equals(installationMethod)) {
            return store == null ? null : store.getLocation();
        }
        if (serviceAddress == null || serviceAddress.trim().isEmpty()) {
            throw new ServiceException("请选择上门安装地址");
        }
        return serviceAddress.trim();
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
        vo.setAccessoryImage(accessoryImageStorageService.resolveDisplayUrl(entity.getAccessoryImage()));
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
}
