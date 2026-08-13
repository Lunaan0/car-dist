package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DistBusinessAttributionSnapshotServiceTest {

    @Test
    void shouldSelectNearestEffectiveManagerFromReferralChain() {
        IDistUserService userService = mock(IDistUserService.class);
        DistUserRoleService roleService = mock(DistUserRoleService.class);
        StoreEmploymentService employmentService = mock(StoreEmploymentService.class);
        DistUser buyer = user(1L, 11L);
        DistUser directReferrer = user(2L, 11L);
        DistUser nearestManager = user(3L, 11L);
        DistUser fartherManager = user(4L, 11L);
        when(userService.tracePromotionUpline(1L))
            .thenReturn(List.of(buyer, directReferrer, nearestManager, fartherManager));
        when(roleService.getById(2L)).thenReturn(new DistUserRole());
        when(roleService.getById(3L)).thenReturn(effectiveManagerRole());
        when(roleService.getById(4L)).thenReturn(effectiveManagerRole());
        when(employmentService.isEffectiveManager(3L, 11L)).thenReturn(true);
        DistBusinessAttributionSnapshotService service = new DistBusinessAttributionSnapshotService(
            userService,
            mock(IDistStoreService.class),
            roleService,
            employmentService,
            mock(IDeliveryRuleConfigService.class),
            mock(OwnerSalesmanAttributionService.class),
            new ObjectMapper()
        );

        Long managerId = ReflectionTestUtils.invokeMethod(service, "resolveManagerScope", 1L, 11L);

        assertEquals(3L, managerId);
        verify(userService).tracePromotionUpline(1L);
        verify(userService, never()).traceUpline(1L);
    }

    private static DistUser user(Long id, Long storeId) {
        DistUser user = new DistUser();
        user.setId(id);
        user.setStoreId(storeId);
        return user;
    }

    private static DistUserRole effectiveManagerRole() {
        DistUserRole role = new DistUserRole();
        role.setIsMarketingMgr(true);
        role.setMgrStatus("effective");
        role.setContractSigned(true);
        return role;
    }
}
