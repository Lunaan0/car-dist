package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.StoreServiceOrderQueryDTO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StoreOrderCenterServiceTest {

    @Test
    void shouldRejectNonStoreUserBeforeQueryingAnyOrder() {
        Fixture fixture = new Fixture();
        DistUser user = new DistUser();
        user.setId(10L);
        user.setStoreId(20L);
        user.setRoleType(DistUserRoleType.SALESMAN);
        when(fixture.userMapper.selectById(10L)).thenReturn(user);

        assertThrows(ServiceException.class,
            () -> fixture.service.listAfterSaleCases(10L, new StoreServiceOrderQueryDTO()));

        verify(fixture.carOrderMapper, never()).selectList(org.mockito.ArgumentMatchers.any());
        verify(fixture.afterSaleCaseMapper, never()).selectPage(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldRejectDisabledStoreBeforeQueryingServiceOrders() {
        Fixture fixture = new Fixture();
        DistUser user = new DistUser();
        user.setId(10L);
        user.setStoreId(20L);
        user.setRoleType(DistUserRoleType.STORE);
        user.setStatus(false);
        when(fixture.userMapper.selectById(10L)).thenReturn(user);

        DistStore store = new DistStore();
        store.setId(20L);
        store.setStatus("1");
        when(fixture.storeService.getById(20L)).thenReturn(store);

        assertThrows(ServiceException.class,
            () -> fixture.service.listMaintenanceOrders(10L, new StoreServiceOrderQueryDTO()));

        verify(fixture.maintenanceOrderMapper, never()).selectPage(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    private static class Fixture {
        private final DistAfterSaleCaseMapper afterSaleCaseMapper = mock(DistAfterSaleCaseMapper.class);
        private final DistMaintenanceOrderMapper maintenanceOrderMapper = mock(DistMaintenanceOrderMapper.class);
        private final DistRescueOrderMapper rescueOrderMapper = mock(DistRescueOrderMapper.class);
        private final DistServiceTechnicianMapper technicianMapper = mock(DistServiceTechnicianMapper.class);
        private final DistOrderMapper carOrderMapper = mock(DistOrderMapper.class);
        private final DistUserMapper userMapper = mock(DistUserMapper.class);
        private final IDistStoreService storeService = mock(IDistStoreService.class);
        private final StoreOrderCenterService service = new StoreOrderCenterService(afterSaleCaseMapper,
            maintenanceOrderMapper, rescueOrderMapper, technicianMapper, carOrderMapper, userMapper, storeService);
    }
}
