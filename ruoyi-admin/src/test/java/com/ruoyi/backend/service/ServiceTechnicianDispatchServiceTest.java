package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.IDistServiceTechnicianService;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceTechnicianDispatchServiceTest {

    @Mock private IDistServiceTechnicianService technicianService;
    @Mock private IDistMaintenanceOrderService maintenanceOrderService;
    @Mock private IDistRescueOrderService rescueOrderService;

    @InjectMocks private ServiceTechnicianDispatchService service;

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "technician-dispatch-test"),
            DistMaintenanceOrder.class);
    }

    @Test
    void shouldRejectReassignmentAfterMaintenanceOrderWasAccepted() {
        DistMaintenanceOrder order = new DistMaintenanceOrder();
        order.setId(1L);
        order.setDelFlag("0");
        order.setOrderStatus("1");
        when(maintenanceOrderService.getById(1L)).thenReturn(order);

        assertThrows(ServiceException.class, () -> service.assign("maintenance", 1L, 2L));
        verify(technicianService, never()).requireAssignable(2L, "MAINTENANCE");
        verify(maintenanceOrderService, never()).update(any(LambdaUpdateWrapper.class));
    }

    @Test
    void shouldRejectAssignmentWhenAnotherRequestChangedOrderFirst() {
        DistMaintenanceOrder order = new DistMaintenanceOrder();
        order.setId(2L);
        order.setDelFlag("0");
        order.setOrderStatus("0");
        DistServiceTechnician technician = new DistServiceTechnician();
        technician.setId(3L);
        when(technicianService.requireAssignable(3L, "MAINTENANCE")).thenReturn(technician);
        when(maintenanceOrderService.getById(2L)).thenReturn(order);
        when(maintenanceOrderService.update(any(LambdaUpdateWrapper.class))).thenReturn(false);

        assertThrows(ServiceException.class, () -> service.assign("maintenance", 2L, 3L));
    }
}
