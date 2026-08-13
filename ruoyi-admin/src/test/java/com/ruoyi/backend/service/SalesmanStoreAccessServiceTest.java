package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SalesmanStoreAccessServiceTest {

    private final IDistUserService distUserService = mock(IDistUserService.class);
    private final IDistStoreService distStoreService = mock(IDistStoreService.class);
    private final SalesmanStoreAccessService service =
        new SalesmanStoreAccessService(distUserService, distStoreService);

    @Test
    void shouldAllowActiveSalesmanInEnabledStore() {
        DistUser salesman = salesman("active");
        when(distUserService.getById(8L)).thenReturn(salesman);
        when(distStoreService.getById(11L)).thenReturn(enabledStore());

        assertSame(salesman, service.requireActiveSalesmanStore(8L));
    }

    @Test
    void shouldAllowLegacySalesmanWithoutJobStatus() {
        DistUser salesman = salesman(null);
        when(distUserService.getById(8L)).thenReturn(salesman);
        when(distStoreService.getById(11L)).thenReturn(enabledStore());

        assertSame(salesman, service.requireActiveSalesmanStore(8L));
    }

    @Test
    void shouldRejectSalesmanWithNonActiveJobStatus() {
        for (String jobStatus : new String[] {"pending", "suspended", "transferred", "left"}) {
            when(distUserService.getById(8L)).thenReturn(salesman(jobStatus));

            assertThrows(ServiceException.class, () -> service.requireActiveSalesmanStore(8L), jobStatus);
        }
    }

    @Test
    void shouldRejectSalesmanInDisabledStore() {
        when(distUserService.getById(8L)).thenReturn(salesman("active"));
        DistStore store = enabledStore();
        store.setStatus("1");
        when(distStoreService.getById(11L)).thenReturn(store);

        assertThrows(ServiceException.class, () -> service.requireActiveSalesmanStore(8L));
    }

    private static DistUser salesman(String jobStatus) {
        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(11L);
        salesman.setRoleType(DistUserRoleType.SALESMAN);
        salesman.setStatus(false);
        salesman.setJobStatus(jobStatus);
        return salesman;
    }

    private static DistStore enabledStore() {
        DistStore store = new DistStore();
        store.setId(11L);
        store.setStatus("0");
        return store;
    }
}
