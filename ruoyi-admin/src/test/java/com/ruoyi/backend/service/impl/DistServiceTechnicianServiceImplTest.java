package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DistServiceTechnicianServiceImplTest {

    @Mock private DistServiceTechnicianMapper technicianMapper;
    @Mock private IDistUserService distUserService;

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "technician-audit-test"),
            DistServiceTechnician.class);
    }

    @Test
    void shouldRejectAuditWhenAnotherReviewerHandledApplicationFirst() {
        DistServiceTechnicianServiceImpl service = new DistServiceTechnicianServiceImpl(distUserService);
        ReflectionTestUtils.setField(service, "baseMapper", technicianMapper);
        DistServiceTechnician technician = new DistServiceTechnician();
        technician.setId(1L);
        technician.setUserId(2L);
        technician.setAuditStatus("PENDING");
        technician.setDelFlag("0");
        when(technicianMapper.selectById(1L)).thenReturn(technician);
        when(technicianMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        ServiceTechnicianAuditDTO dto = new ServiceTechnicianAuditDTO();
        dto.setTechnicianId(1L);
        dto.setAuditStatus("APPROVED");

        assertThrows(ServiceException.class, () -> service.audit(dto));
    }
}
