package com.ruoyi.backend.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.CartUpdateDTO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;
import com.ruoyi.backend.infrastructure.storage.AccessoryImageStorageService;
import com.ruoyi.backend.service.domain.cart.CartSummaryCalculator;
import com.ruoyi.backend.mapper.DistAccessoryMapper;
import com.ruoyi.backend.service.ICartService;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CartServiceImpl implements ICartService {

    private static final String CART_KEY_PREFIX = "cart:user:";
    private static final int CART_EXPIRE_DAYS = 7;

    private final RedisCache redisCache;
    private final DistAccessoryMapper accessoryMapper;
    private final ObjectMapper objectMapper;
    private final AccessoryImageStorageService accessoryImageStorageService;

    @Override
    public void add(CartAddDTO dto, Long userId) {
        DistAccessory accessory = getAvailableAccessory(dto.getProductId());
        String key = buildKey(userId);
        String field = String.valueOf(dto.getProductId());

        CartItem existing = getCartItem(key, field);
        if (isLocked(existing)) {
            throw new ServiceException("商品正在待付款订单中，暂不能修改");
        }
        int currentQuantity = isValidCartItem(existing) ? existing.getQuantity() : 0;
        int targetQuantity = currentQuantity + dto.getQuantity();
        validateStock(accessory, targetQuantity);

        boolean selected = existing == null || existing.getSelected() == null || existing.getSelected();
        CartItem item = new CartItem(dto.getProductId(), targetQuantity, selected, null);
        saveCartItem(key, field, item);
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public List<CartItemVo> list(Long userId) {
        String key = buildKey(userId);
        Map<String, String> hashEntries = redisCache.getCacheMap(key);
        if (hashEntries == null || hashEntries.isEmpty()) {
            return Collections.emptyList();
        }

        List<CartItem> items = new ArrayList<>();
        Set<String> invalidFields = new LinkedHashSet<>();
        for (Map.Entry<String, String> entry : hashEntries.entrySet()) {
            CartItem item = parseCartItem(entry.getValue());
            if (!isValidCartItem(item)) {
                invalidFields.add(entry.getKey());
                continue;
            }
            items.add(item);
        }

        if (items.isEmpty()) {
            removeInvalidFields(key, invalidFields);
            return Collections.emptyList();
        }

        List<Long> productIds = items.stream()
                .map(CartItem::getProductId)
                .collect(Collectors.toList());
        List<DistAccessory> accessories = accessoryMapper.selectBatchIds(productIds);
        Map<Long, DistAccessory> accessoryMap = accessories.stream()
                .filter(this::isOnShelf)
                .collect(Collectors.toMap(DistAccessory::getId, accessory -> accessory));

        List<CartItemVo> vos = new ArrayList<>();
        for (CartItem item : items) {
            DistAccessory accessory = accessoryMap.get(item.getProductId());
            if (accessory == null) {
                invalidFields.add(String.valueOf(item.getProductId()));
                continue;
            }

            BigDecimal price = accessory.getPrice() == null ? BigDecimal.ZERO : accessory.getPrice();
            Integer stock = accessory.getStock() == null ? 0 : accessory.getStock();

            CartItemVo vo = new CartItemVo();
            vo.setProductId(item.getProductId());
            vo.setAccessoryName(accessory.getAccessoryName());
            vo.setAccessoryImage(accessoryImageStorageService.resolveDisplayUrl(accessory.getAccessoryImage()));
            vo.setPrice(price);
            vo.setMarketPrice(accessory.getMarketPrice());
            vo.setStock(stock);
            vo.setQuantity(item.getQuantity());
            vo.setSelected(item.getSelected());
            vo.setPendingOrderId(item.getPendingOrderId());
            vo.setSubtotal(price.multiply(BigDecimal.valueOf(item.getQuantity())));
            vos.add(vo);
        }

        removeInvalidFields(key, invalidFields);
        return vos;
    }

    @Override
    public void update(CartUpdateDTO dto, Long userId) {
        DistAccessory accessory = getAvailableAccessory(dto.getProductId());
        String key = buildKey(userId);
        String field = String.valueOf(dto.getProductId());

        CartItem existing = getCartItem(key, field);
        if (!isValidCartItem(existing)) {
            throw new ServiceException("购物车中不存在该商品");
        }
        assertNotLocked(existing);

        validateStock(accessory, dto.getQuantity());
        existing.setQuantity(dto.getQuantity());
        saveCartItem(key, field, existing);
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public void decrease(Long productId, Long userId) {
        DistAccessory accessory = getAvailableAccessory(productId);
        String key = buildKey(userId);
        String field = String.valueOf(productId);

        CartItem existing = getCartItem(key, field);
        if (!isValidCartItem(existing)) {
            throw new ServiceException("购物车中不存在该商品");
        }
        assertNotLocked(existing);

        int targetQuantity = existing.getQuantity() - 1;
        if (targetQuantity <= 0) {
            redisCache.deleteCacheMapValue(key, field);
            return;
        }

        validateStock(accessory, targetQuantity);
        existing.setQuantity(targetQuantity);
        saveCartItem(key, field, existing);
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public void remove(Long productId, Long userId) {
        String key = buildKey(userId);
        CartItem existing = getCartItem(key, String.valueOf(productId));
        assertNotLocked(existing);
        redisCache.deleteCacheMapValue(key, String.valueOf(productId));
    }

    @Override
    public void toggleSelect(Long productId, Long userId) {
        String key = buildKey(userId);
        String field = String.valueOf(productId);

        CartItem existing = getCartItem(key, field);
        if (!isValidCartItem(existing)) {
            throw new ServiceException("购物车中不存在该商品");
        }
        assertNotLocked(existing);

        existing.setSelected(!Boolean.TRUE.equals(existing.getSelected()));
        saveCartItem(key, field, existing);
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public void selectAll(Boolean selected, Long userId) {
        String key = buildKey(userId);
        Map<String, String> hashEntries = redisCache.getCacheMap(key);
        if (hashEntries == null || hashEntries.isEmpty()) {
            return;
        }

        boolean targetSelected = Boolean.TRUE.equals(selected);
        Set<String> invalidFields = new LinkedHashSet<>();
        for (Map.Entry<String, String> entry : hashEntries.entrySet()) {
            CartItem item = parseCartItem(entry.getValue());
            if (!isValidCartItem(item)) {
                invalidFields.add(entry.getKey());
                continue;
            }
            if (isLocked(item)) {
                continue;
            }
            item.setSelected(targetSelected);
            saveCartItem(key, entry.getKey(), item);
        }

        removeInvalidFields(key, invalidFields);
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public void clear(Long userId) {
        String key = buildKey(userId);
        Map<String, String> hashEntries = redisCache.getCacheMap(key);
        if (hashEntries == null || hashEntries.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> entry : hashEntries.entrySet()) {
            CartItem item = parseCartItem(entry.getValue());
            if (!isLocked(item)) {
                redisCache.deleteCacheMapValue(key, entry.getKey());
            }
        }
    }

    @Override
    public void lockForOrder(Long orderId, Long userId, List<CartItemVo> selectedItems) {
        if (orderId == null || selectedItems == null || selectedItems.isEmpty()) {
            throw new ServiceException("待付款订单缺少锁定商品");
        }
        String key = buildKey(userId);
        Map<String, CartItem> itemsToLock = new java.util.LinkedHashMap<>();
        for (CartItemVo selectedItem : selectedItems) {
            String field = String.valueOf(selectedItem.getProductId());
            CartItem item = getCartItem(key, field);
            if (!isValidCartItem(item) || !Boolean.TRUE.equals(item.getSelected()) || isLocked(item)
                || !Objects.equals(item.getQuantity(), selectedItem.getQuantity())) {
                throw new ServiceException("购物车商品状态已变化，请刷新后重试");
            }
            itemsToLock.put(field, item);
        }
        for (Map.Entry<String, CartItem> entry : itemsToLock.entrySet()) {
            CartItem item = entry.getValue();
            item.setPendingOrderId(orderId);
            item.setSelected(false);
            saveCartItem(key, entry.getKey(), item);
        }
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public void releaseOrderItems(Long orderId, Long userId) {
        updateOrderItems(orderId, userId, false);
    }

    @Override
    public void removeOrderItems(Long orderId, Long userId) {
        updateOrderItems(orderId, userId, true);
    }

    @Override
    public Long getPendingOrderId(Long userId) {
        Map<String, String> hashEntries = redisCache.getCacheMap(buildKey(userId));
        if (hashEntries == null || hashEntries.isEmpty()) {
            return null;
        }
        for (String json : hashEntries.values()) {
            CartItem item = parseCartItem(json);
            if (isLocked(item)) {
                return item.getPendingOrderId();
            }
        }
        return null;
    }

    @Override
    public CartSummaryVO summary(Long userId) {
        return CartSummaryCalculator.calculate(list(userId));
    }

    private String buildKey(Long userId) {
        return CART_KEY_PREFIX + userId;
    }

    /**
     * 购物车只允许保留配件商城中当前可售的商品。
     * 加购和改数量时统一做可售校验，避免将下架商品继续留在购买链路中。
     */
    private DistAccessory getAvailableAccessory(Long productId) {
        DistAccessory accessory = accessoryMapper.selectById(productId);
        if (!isOnShelf(accessory)) {
            throw new ServiceException("商品不存在或已下架");
        }
        return accessory;
    }

    private boolean isOnShelf(DistAccessory accessory) {
        return accessory != null && "0".equals(accessory.getStatus());
    }

    private boolean isValidCartItem(CartItem item) {
        return item != null
                && item.getProductId() != null
                && item.getQuantity() != null
                && item.getQuantity() > 0;
    }

    private boolean isLocked(CartItem item) {
        return item != null && item.getPendingOrderId() != null;
    }

    private void assertNotLocked(CartItem item) {
        if (isLocked(item)) {
            throw new ServiceException("商品正在待付款订单中，暂不能修改");
        }
    }

    private void updateOrderItems(Long orderId, Long userId, boolean remove) {
        if (orderId == null) {
            return;
        }
        String key = buildKey(userId);
        Map<String, String> hashEntries = redisCache.getCacheMap(key);
        if (hashEntries == null || hashEntries.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> entry : hashEntries.entrySet()) {
            CartItem item = parseCartItem(entry.getValue());
            if (!isLocked(item) || !Objects.equals(orderId, item.getPendingOrderId())) {
                continue;
            }
            if (remove) {
                redisCache.deleteCacheMapValue(key, entry.getKey());
            } else {
                item.setPendingOrderId(null);
                item.setSelected(true);
                saveCartItem(key, entry.getKey(), item);
            }
        }
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    /**
     * 购物车数量要与当前库存保持一致。
     * 这里不自动截断数量，而是返回明确异常，让前端提示用户重新确认购买数量。
     */
    private void validateStock(DistAccessory accessory, Integer targetQuantity) {
        int stock = accessory.getStock() == null ? 0 : accessory.getStock();
        if (targetQuantity == null || targetQuantity < 1) {
            throw new ServiceException("商品数量必须大于 0");
        }
        if (stock < 1) {
            throw new ServiceException("商品库存不足");
        }
        if (targetQuantity > stock) {
            throw new ServiceException("加入购物车数量超过当前库存");
        }
    }

    private void removeInvalidFields(String key, Set<String> invalidFields) {
        if (invalidFields == null || invalidFields.isEmpty()) {
            return;
        }
        for (String invalidField : invalidFields) {
            redisCache.deleteCacheMapValue(key, invalidField);
        }
    }

    private CartItem getCartItem(String key, String field) {
        String json = redisCache.getCacheMapValue(key, field);
        return parseCartItem(json);
    }

    private void saveCartItem(String key, String field, CartItem item) {
        try {
            String json = objectMapper.writeValueAsString(item);
            redisCache.setCacheMapValue(key, field, json);
        } catch (JsonProcessingException e) {
            throw new ServiceException("序列化购物车数据失败");
        }
    }

    private CartItem parseCartItem(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, CartItem.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CartItem {
        private Long productId;
        private Integer quantity;
        private Boolean selected;
        private Long pendingOrderId;
    }
}
