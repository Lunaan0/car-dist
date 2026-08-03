package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 运营追踪和预警规则共享的只读实体查询组件。
 *
 * <p>两个运营组件都需要按 ID 批量补齐订单、客户和门店上下文。集中后统一过滤空 ID、去重并返回
 * ID 映射，避免任一规则退化成逐条查询；该组件不写入任何业务数据。</p>
 */
@Component
@RequiredArgsConstructor
class OpsEntityLookup {

    private final DistOrderMapper orderMapper;
    private final DistUserMapper userMapper;
    private final DistStoreMapper storeMapper;

    Map<Long, CarOrder> loadOrderMap(Collection<Long> orderIds) {
        return loadMap(orderIds, orderMapper::selectBatchIds, CarOrder::getId);
    }

    Map<Long, DistUser> loadUserMap(Collection<Long> userIds) {
        return loadMap(userIds, userMapper::selectBatchIds, DistUser::getId);
    }

    Map<Long, DistStore> loadStoreMap(Collection<Long> storeIds) {
        return loadMap(storeIds, storeMapper::selectBatchIds, DistStore::getId);
    }

    /** 历史订单未写入客户字段时沿用旧的下单用户字段，保证运营上下文不丢失。 */
    Long resolveCustomerUserId(CarOrder order) {
        if (order == null) {
            return null;
        }
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private <T> Map<Long, T> loadMap(Collection<Long> ids,
                                     Function<Collection<Long>, java.util.List<T>> loader,
                                     Function<T, Long> idExtractor) {
        Set<Long> validIds = normalizeIds(ids);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return loader.apply(validIds).stream()
            .collect(Collectors.toMap(idExtractor, Function.identity()));
    }

    private Set<Long> normalizeIds(Collection<Long> ids) {
        if (ids == null) {
            return Collections.emptySet();
        }
        return ids.stream()
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
