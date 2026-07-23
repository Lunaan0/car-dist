package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.dto.ServiceOrderPageDTO;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceOrderCenterServiceImplTest {

    @Mock private DistAccessoryOrderMapper accessoryOrderMapper;
    @Mock private DistChargingOrderMapper chargingOrderMapper;
    @Mock private DistMaintenanceOrderMapper maintenanceOrderMapper;
    @Mock private DistRescueOrderMapper rescueOrderMapper;

    @Test
    void shouldCapServiceOrderPageSize() {
        ServiceOrderCenterServiceImpl service = new ServiceOrderCenterServiceImpl(
            accessoryOrderMapper, chargingOrderMapper, maintenanceOrderMapper, rescueOrderMapper);
        when(accessoryOrderMapper.selectPage(any(Page.class), any()))
            .thenAnswer(invocation -> invocation.getArgument(0));

        ServiceOrderPageDTO query = new ServiceOrderPageDTO();
        query.setOrderType("accessory");
        query.setPageNum(0);
        query.setPageSize(1000);

        IPage<?> result = service.list(query);

        ArgumentCaptor<Page<DistAccessoryOrder>> pageCaptor = ArgumentCaptor.forClass(Page.class);
        verify(accessoryOrderMapper).selectPage(pageCaptor.capture(), any());
        assertEquals(1L, pageCaptor.getValue().getCurrent());
        assertEquals(100L, pageCaptor.getValue().getSize());
        assertEquals(100L, result.getSize());
    }

    @Test
    void shouldSoftDeleteCompletedAccessoryOrder() {
        ServiceOrderCenterServiceImpl service = new ServiceOrderCenterServiceImpl(
            accessoryOrderMapper, chargingOrderMapper, maintenanceOrderMapper, rescueOrderMapper);
        DistAccessoryOrder order = new DistAccessoryOrder();
        order.setOrderStatus(2);
        when(accessoryOrderMapper.selectById(10L)).thenReturn(order);
        when(accessoryOrderMapper.deleteById(10L)).thenReturn(1);

        service.softDelete("accessory", 10L);

        verify(accessoryOrderMapper).deleteById(10L);
    }

    @Test
    void shouldRejectSoftDeleteForProcessingAccessoryOrder() {
        ServiceOrderCenterServiceImpl service = new ServiceOrderCenterServiceImpl(
            accessoryOrderMapper, chargingOrderMapper, maintenanceOrderMapper, rescueOrderMapper);
        DistAccessoryOrder order = new DistAccessoryOrder();
        order.setOrderStatus(1);
        when(accessoryOrderMapper.selectById(10L)).thenReturn(order);

        assertThrows(RuntimeException.class, () -> service.softDelete("accessory", 10L));

        verify(accessoryOrderMapper, never()).deleteById(10L);
    }
}
