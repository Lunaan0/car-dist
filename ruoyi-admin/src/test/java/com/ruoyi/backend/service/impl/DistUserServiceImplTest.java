package com.ruoyi.backend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserChangeLogMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.service.IDistOrganizationTreeService;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DistUserServiceImplTest {

    @Mock private IDistOrganizationTreeService organizationTreeService;
    @Mock private DistStoreMapper storeMapper;
    @Mock private DistUserChangeLogMapper changeLogMapper;
    @Mock private DistAccessScopeService accessScopeService;
    @Mock private DistUserMapper userMapper;

    private DistUserServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DistUserServiceImpl(
            organizationTreeService,
            storeMapper,
            changeLogMapper,
            accessScopeService,
            new ObjectMapper()
        );
        ReflectionTestUtils.setField(service, "baseMapper", userMapper);
    }

    @Test
    void shouldRejectIndirectPromotionCycle() {
        DistUser current = user(3L, null);
        DistUser referrer = user(1L, 2L);
        DistUser intermediary = user(2L, 3L);
        when(userMapper.selectById(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            if (id.equals(3L)) {
                return current;
            }
            if (id.equals(2L)) {
                return intermediary;
            }
            return null;
        });
        when(userMapper.selectOne(any(), anyBoolean())).thenReturn(referrer);

        assertThrows(ServiceException.class, () -> service.bindPromoter(3L, "PROMO-A"));

        verify(userMapper, never()).updateById(any(DistUser.class));
    }

    @Test
    void shouldResolveRequiredAppUserWithExistingErrorContract() {
        DistUser user = user(8L, null);
        when(userMapper.selectById(8L)).thenReturn(user);

        assertSame(user, service.getRequiredAppUser(8L));
        assertThrows(ServiceException.class, () -> service.getRequiredAppUser(null));
        when(userMapper.selectById(9L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.getRequiredAppUser(9L));
    }

    private DistUser user(Long id, Long referrerId) {
        DistUser user = new DistUser();
        user.setId(id);
        user.setReferrerId(referrerId);
        user.setStatus(false);
        return user;
    }
}
