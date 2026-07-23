package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.dto.AfterSaleCaseHandleDTO;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseEventMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AfterSaleCaseServiceImplTest {

    @Mock private DistAfterSaleCaseMapper caseMapper;
    @Mock private DistAfterSaleCaseEventMapper eventMapper;
    @Mock private DistMaintenanceOrderMapper maintenanceOrderMapper;
    @Mock private DistOrderMapper orderMapper;
    @Mock private CarOrderInfoMapper orderInfoMapper;
    @Mock private DistUserMapper userMapper;

    @InjectMocks private AfterSaleCaseServiceImpl service;

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "after-sale-case-test"),
            DistAfterSaleCase.class);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectHandleWhenStatusChangedConcurrently() {
        SysUser user = new SysUser();
        user.setUserName("after-sales-auditor");
        LoginUser loginUser = new LoginUser();
        loginUser.setUser(user);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(loginUser, null));

        DistAfterSaleCase caseEntity = new DistAfterSaleCase();
        caseEntity.setId(1L);
        caseEntity.setCaseStatus("pending");
        when(caseMapper.selectById(1L)).thenReturn(caseEntity);
        when(caseMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        AfterSaleCaseHandleDTO dto = new AfterSaleCaseHandleDTO();
        dto.setCaseId(1L);
        dto.setTargetStatus("assigned");
        dto.setContent("分派处理人");

        assertThrows(ServiceException.class, () -> service.handleCase(dto));
    }
}
