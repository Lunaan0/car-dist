package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppRescueVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianPerformanceVO;
import com.ruoyi.backend.enums.RescueOrderStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppRescueServiceTest {

    @Test
    void shouldExposeTechnicianInformationWhileTechnicianIsOnTheWay() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistRescueServiceService rescueServiceService = mock(IDistRescueServiceService.class);
        IDistRescueOrderService rescueOrderService = mock(IDistRescueOrderService.class);
        IDistServiceTechnicianService technicianService = mock(IDistServiceTechnicianService.class);
        RescueEmergencyContactConfigService contactConfigService = mock(RescueEmergencyContactConfigService.class);
        AppRescueService service = new AppRescueService(userService, rescueServiceService, rescueOrderService,
            technicianService, contactConfigService);

        DistRescueOrder order = new DistRescueOrder();
        order.setId(101L);
        order.setTechnicianId(201L);
        order.setOrderStatus(RescueOrderStatus.ON_THE_WAY.getCode());
        DistServiceTechnician technician = new DistServiceTechnician();
        technician.setId(201L);
        technician.setName("救援技师");
        technician.setPhone("13800138000");
        ServiceTechnicianPerformanceVO performance = new ServiceTechnicianPerformanceVO();
        performance.setServiceCount(12);
        performance.setRating(new BigDecimal("4.50"));
        when(userService.getRequiredAppUser(10L)).thenReturn(new DistUser());
        when(rescueOrderService.getAppOrderDetail(10L, 101L)).thenReturn(order);
        when(rescueOrderService.listOrderProgress(101L)).thenReturn(Collections.emptyList());
        when(technicianService.getById(201L)).thenReturn(technician);
        when(technicianService.getLivePerformance(201L)).thenReturn(performance);

        AppRescueVO.OrderDetailVO detail = service.getOrderDetail(10L, 101L);

        assertEquals(201L, detail.getTechnicianId());
        assertNotNull(detail.getTechnician());
        assertEquals("救援技师", detail.getTechnician().getName());
        assertEquals("13800138000", detail.getTechnician().getPhone());
        assertNull(detail.getTechnician().getServiceCount());
        assertNull(detail.getTechnician().getRating());

        ServiceTechnicianPerformanceVO currentPerformance = service.getTechnicianPerformance(10L, 101L);
        assertEquals(12, currentPerformance.getServiceCount());
        assertEquals(new BigDecimal("4.50"), currentPerformance.getRating());
    }

    @Test
    void shouldHideTechnicianInformationForCancelledOrder() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistRescueServiceService rescueServiceService = mock(IDistRescueServiceService.class);
        IDistRescueOrderService rescueOrderService = mock(IDistRescueOrderService.class);
        IDistServiceTechnicianService technicianService = mock(IDistServiceTechnicianService.class);
        RescueEmergencyContactConfigService contactConfigService = mock(RescueEmergencyContactConfigService.class);
        AppRescueService service = new AppRescueService(userService, rescueServiceService, rescueOrderService,
            technicianService, contactConfigService);

        DistRescueOrder order = new DistRescueOrder();
        order.setId(100L);
        order.setTechnicianId(200L);
        order.setOrderStatus(RescueOrderStatus.CANCELLED.getCode());
        order.setDistance(new BigDecimal("3.2"));
        order.setEstimatedArrivalMin(12);
        when(userService.getRequiredAppUser(10L)).thenReturn(new DistUser());
        when(rescueOrderService.getAppOrderDetail(10L, 100L)).thenReturn(order);
        when(rescueOrderService.listOrderProgress(100L)).thenReturn(Collections.emptyList());

        AppRescueVO.OrderDetailVO detail = service.getOrderDetail(10L, 100L);

        assertNull(detail.getTechnicianId());
        assertNull(detail.getTechnician());
        assertNull(detail.getDistance());
        assertNull(detail.getEstimatedArrivalMin());
        verify(technicianService, never()).getById(200L);
    }
}
