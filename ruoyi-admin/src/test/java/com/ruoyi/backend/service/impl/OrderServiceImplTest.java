package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.mapper.CarVehicleMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.ICarSalePackageService;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistAgentSnapshotService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.common.core.domain.entity.SysRole;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock private DistOrderMapper distOrderMapper;
    @Mock private CarOrderInfoMapper carOrderInfoMapper;
    @Mock private CarVehicleMapper carVehicleMapper;
    @Mock private CarVariantMapper carVariantMapper;
    @Mock private PriceCalculateService priceCalculateService;
    @Mock private ICarSalePackageService carSalePackageService;
    @Mock private IDistUserService distUserService;
    @Mock private IDistAgentSnapshotService distAgentSnapshotService;
    @Mock private IDeliveryRuleConfigService deliveryRuleConfigService;

    @InjectMocks private OrderServiceImpl service;

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "order-claim-test"), CarOrder.class);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectDepartmentScopedUserClaimingUnassignedOrderById() {
        setSecurityContext("3");
        CarOrder order = new CarOrder();
        order.setId(1L);
        when(distOrderMapper.selectById(1L)).thenReturn(order);

        assertThrows(ServiceException.class, () -> service.claimOrder(1L));
        verify(distOrderMapper, never()).update(isNull(), any(LambdaUpdateWrapper.class));
    }

    @Test
    void shouldRejectClaimWhenAnotherRequestAssignedOrderFirst() {
        setSecurityContext("5");
        CarOrder order = new CarOrder();
        order.setId(2L);
        when(distOrderMapper.selectById(2L)).thenReturn(order);
        when(distOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        assertThrows(ServiceException.class, () -> service.claimOrder(2L));
    }

    private void setSecurityContext(String dataScope) {
        SysRole role = new SysRole();
        role.setDataScope(dataScope);
        SysUser user = new SysUser();
        user.setUserId(2L);
        user.setDeptId(10L);
        user.setUserName("order-operator");
        user.setRoles(Collections.singletonList(role));
        LoginUser loginUser = new LoginUser(2L, 10L, user, Collections.emptySet());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(loginUser, null));
    }
}
