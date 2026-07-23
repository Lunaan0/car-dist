package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.dto.FinanceCaseTransitionDTO;
import com.ruoyi.backend.mapper.CarFinanceApprovalRecordMapper;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarFinanceMaterialMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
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
class CarFinanceServiceImplTest {

    @Mock private CarFinanceCaseMapper financeCaseMapper;
    @Mock private CarFinanceMaterialMapper financeMaterialMapper;
    @Mock private CarFinanceApprovalRecordMapper approvalRecordMapper;
    @Mock private DistOrderMapper orderMapper;
    @Mock private CarOrderInfoMapper orderInfoMapper;
    @Mock private CarOrderRepaymentRecordMapper repaymentRecordMapper;
    @Mock private CarVariantMapper carVariantMapper;
    @Mock private DistUserMapper distUserMapper;

    @InjectMocks private CarFinanceServiceImpl service;

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "finance-case-test"),
            CarFinanceCase.class);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectTransitionWhenStatusChangedConcurrently() {
        SysUser user = new SysUser();
        user.setUserName("finance-auditor");
        LoginUser loginUser = new LoginUser();
        loginUser.setUser(user);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(loginUser, null));

        CarFinanceCase financeCase = new CarFinanceCase();
        financeCase.setId(1L);
        financeCase.setStatus(CarFinanceServiceImpl.DRAFT);
        when(financeCaseMapper.selectById(1L)).thenReturn(financeCase);
        when(financeCaseMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        FinanceCaseTransitionDTO dto = new FinanceCaseTransitionDTO();
        dto.setFinanceCaseId(1L);
        dto.setTargetStatus(CarFinanceServiceImpl.MATERIAL_REVIEW);

        assertThrows(ServiceException.class, () -> service.transition(dto));
    }

    @Test
    void shouldRejectManualSettlementBeforeEveryRepaymentIsRegistered() {
        CarFinanceCase financeCase = new CarFinanceCase();
        financeCase.setId(2L);
        financeCase.setOrderId(100L);
        financeCase.setStatus(CarFinanceServiceImpl.REPAYING);
        financeCase.setTotalPeriods(12);
        financeCase.setApprovedAmountCents(12000L);
        when(financeCaseMapper.selectById(2L)).thenReturn(financeCase);
        when(repaymentRecordMapper.selectList(any())).thenReturn(Collections.emptyList());

        FinanceCaseTransitionDTO dto = new FinanceCaseTransitionDTO();
        dto.setFinanceCaseId(2L);
        dto.setTargetStatus(CarFinanceServiceImpl.SETTLED);

        assertThrows(ServiceException.class, () -> service.transition(dto));
        verify(financeCaseMapper, never()).update(isNull(), any(LambdaUpdateWrapper.class));
    }
}
