package com.ruoyi.backend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.mapper.CarInsuranceCoverageItemMapper;
import com.ruoyi.backend.mapper.CarInsuranceEventMapper;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.CarInsuranceProductMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CarInsuranceServiceImplTest {

    @Mock private CarInsuranceProductMapper productMapper;
    @Mock private CarInsuranceCoverageItemMapper coverageItemMapper;
    @Mock private CarInsurancePolicyMapper policyMapper;
    @Mock private CarInsuranceEventMapper eventMapper;
    @Mock private DistOrderMapper orderMapper;
    @Mock private CarOrderInfoMapper orderInfoMapper;
    @Mock private ObjectMapper objectMapper;

    @InjectMocks private CarInsuranceServiceImpl service;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectPolicyOwnedByAnotherHandler() {
        SysUser user = new SysUser();
        user.setUserId(2L);
        user.setUserName("insurance-operator");
        LoginUser loginUser = new LoginUser(2L, 10L, user, Collections.emptySet());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(loginUser, null));

        CarInsurancePolicy policy = new CarInsurancePolicy();
        policy.setId(1L);
        policy.setOrderId(10L);
        policy.setHandlerSysUserId(3L);
        CarOrder order = new CarOrder();
        order.setId(10L);
        order.setHandlerSysUserId(3L);
        when(policyMapper.selectById(1L)).thenReturn(policy);
        when(orderMapper.selectById(10L)).thenReturn(order);

        assertThrows(ServiceException.class, () -> service.getPolicy(1L));
    }
}
