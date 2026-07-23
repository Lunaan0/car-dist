package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.backend.entity.vo.AppAccessoryOrderVO;
import com.ruoyi.backend.mapper.DistAccessoryMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.service.ICartService;
import com.ruoyi.backend.service.IDistAccessoryService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppMallServiceTest {

    @Mock private IDistAccessoryService accessoryService;
    @Mock private ICartService cartService;
    @Mock private DistAccessoryMapper accessoryMapper;
    @Mock private DistAccessoryOrderMapper orderMapper;
    @Mock private DistAccessoryOrderItemMapper orderItemMapper;
    @Mock private IDistUserService distUserService;
    @Mock private IDistStoreService distStoreService;

    private AppMallService service;

    @BeforeAll
    static void initializeMybatisMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "accessory-order-test"), DistAccessoryOrder.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "accessory-order-item-test"), DistAccessoryOrderItem.class);
    }

    @BeforeEach
    void setUp() {
        service = new AppMallService(accessoryService, cartService, accessoryMapper, orderMapper, orderItemMapper,
            distUserService, distStoreService);
    }

    @Test
    void shouldLoadOrderItemsInOneBatch() {
        DistAccessoryOrder first = new DistAccessoryOrder();
        first.setId(1L);
        first.setUserId(8L);
        DistAccessoryOrder second = new DistAccessoryOrder();
        second.setId(2L);
        second.setUserId(8L);

        DistAccessoryOrderItem item = new DistAccessoryOrderItem();
        item.setId(11L);
        item.setOrderId(2L);
        item.setAccessoryName("充电转换头");
        when(orderMapper.selectList(any(Wrapper.class))).thenReturn(List.of(first, second));
        when(orderItemMapper.selectList(any(Wrapper.class))).thenReturn(List.of(item));

        List<AppAccessoryOrderVO> result = service.listOrders(8L);

        assertEquals(2, result.size());
        assertEquals(Collections.emptyList(), result.get(0).getItems());
        assertEquals(List.of(item), result.get(1).getItems());
        verify(orderItemMapper).selectList(any(Wrapper.class));
    }

    @Test
    void shouldRejectUnavailableOrderDetail() {
        when(orderMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        assertThrows(ServiceException.class, () -> service.getOrder(99L, 8L));
        verify(orderItemMapper, never()).selectList(any(Wrapper.class));
    }
}
