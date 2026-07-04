package com.ruoyi.backend.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.CartUpdateDTO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;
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
import java.util.*;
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

    @Override
    public void add(CartAddDTO dto, Long userId) {
        String key = buildKey(userId);
        String field = String.valueOf(dto.getProductId());

        CartItem existing = getCartItem(key, field);
        if (existing != null) {
            existing.setQuantity(existing.getQuantity() + dto.getQuantity());
        } else {
            existing = new CartItem(dto.getProductId(), dto.getQuantity(), true);
        }
        saveCartItem(key, field, existing);
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public List<CartItemVo> list(Long userId) {
        String key = buildKey(userId);
        Map<String, String> hashEntries = redisCache.getCacheMap(key);
        if (hashEntries == null || hashEntries.isEmpty()) {
            return Collections.emptyList();
        }

        List<CartItem> items = hashEntries.entrySet().stream()
                .map(e -> parseCartItem(e.getValue()))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        if (items.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> productIds = items.stream().map(CartItem::getProductId).collect(Collectors.toList());
        List<DistAccessory> accessories = accessoryMapper.selectBatchIds(productIds);
        Map<Long, DistAccessory> accessoryMap = accessories.stream()
                .collect(Collectors.toMap(DistAccessory::getId, a -> a));

        List<CartItemVo> vos = new ArrayList<>();
        for (CartItem item : items) {
            DistAccessory accessory = accessoryMap.get(item.getProductId());
            if (accessory == null) {
                continue;
            }
            CartItemVo vo = new CartItemVo();
            vo.setProductId(item.getProductId());
            vo.setAccessoryName(accessory.getAccessoryName());
            vo.setAccessoryImage(accessory.getAccessoryImage());
            vo.setPrice(accessory.getPrice());
            vo.setMarketPrice(accessory.getMarketPrice());
            vo.setStock(accessory.getStock());
            vo.setQuantity(item.getQuantity());
            vo.setSelected(item.getSelected());
            vo.setSubtotal(accessory.getPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            vos.add(vo);
        }
        return vos;
    }

    @Override
    public void update(CartUpdateDTO dto, Long userId) {
        String key = buildKey(userId);
        String field = String.valueOf(dto.getProductId());

        CartItem existing = getCartItem(key, field);
        if (existing == null) {
            throw new ServiceException("购物车中不存在该商品");
        }
        existing.setQuantity(dto.getQuantity());
        saveCartItem(key, field, existing);
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public void remove(Long productId, Long userId) {
        String key = buildKey(userId);
        redisCache.deleteCacheMapValue(key, String.valueOf(productId));
    }

    @Override
    public void toggleSelect(Long productId, Long userId) {
        String key = buildKey(userId);
        String field = String.valueOf(productId);

        CartItem existing = getCartItem(key, field);
        if (existing == null) {
            throw new ServiceException("购物车中不存在该商品");
        }
        existing.setSelected(!existing.getSelected());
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
        for (Map.Entry<String, String> entry : hashEntries.entrySet()) {
            CartItem item = parseCartItem(entry.getValue());
            if (item != null) {
                item.setSelected(selected);
                saveCartItem(key, entry.getKey(), item);
            }
        }
        redisCache.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    @Override
    public void clear(Long userId) {
        redisCache.deleteObject(buildKey(userId));
    }

    @Override
    public CartSummaryVO summary(Long userId) {
        List<CartItemVo> items = list(userId);
        int totalCount = 0;
        BigDecimal totalPrice = BigDecimal.ZERO;
        int selectedCount = 0;

        for (CartItemVo item : items) {
            if (item.getSelected() != null && item.getSelected()) {
                selectedCount += item.getQuantity();
                if (item.getSubtotal() != null) {
                    totalPrice = totalPrice.add(item.getSubtotal());
                }
            }
            totalCount += item.getQuantity();
        }

        CartSummaryVO result = new CartSummaryVO();
        result.setTotalCount(totalCount);
        result.setSelectedCount(selectedCount);
        result.setTotalPrice(totalPrice);
        return result;
    }

    private String buildKey(Long userId) {
        return CART_KEY_PREFIX + userId;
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
    }
}
