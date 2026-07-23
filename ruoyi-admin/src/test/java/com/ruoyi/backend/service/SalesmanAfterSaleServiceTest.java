package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistAfterSaleCaseEvent;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleFollowRecordCreateDTO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAfterSaleCaseEventMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.SalesmanAfterSaleMapper;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SalesmanAfterSaleServiceTest {

    @Test
    void shouldAppendFollowEventForOwnCustomerWithoutChangingFulfillmentOrders() {
        SalesmanAfterSaleMapper salesmanAfterSaleMapper = mock(SalesmanAfterSaleMapper.class);
        DistAfterSaleCaseEventMapper eventMapper = mock(DistAfterSaleCaseEventMapper.class);
        DistOrderMapper carOrderMapper = mock(DistOrderMapper.class);
        DistMaintenanceOrderMapper maintenanceOrderMapper = mock(DistMaintenanceOrderMapper.class);
        DistRescueOrderMapper rescueOrderMapper = mock(DistRescueOrderMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesmanAfterSaleService service = new SalesmanAfterSaleService(salesmanAfterSaleMapper, eventMapper,
            carOrderMapper, maintenanceOrderMapper, rescueOrderMapper, userService, storeService);

        when(userService.getById(8L)).thenReturn(activeSalesman());
        when(storeService.getById(11L)).thenReturn(activeStore());
        DistAfterSaleCase afterSaleCase = new DistAfterSaleCase();
        afterSaleCase.setId(100L);
        when(salesmanAfterSaleMapper.selectCaseByIdForSalesman(8L, 100L)).thenReturn(afterSaleCase);
        when(eventMapper.insert(any(DistAfterSaleCaseEvent.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, DistAfterSaleCaseEvent.class).setId(300L);
            return 1;
        });

        SalesmanAfterSaleFollowRecordCreateDTO dto = new SalesmanAfterSaleFollowRecordCreateDTO();
        dto.setFollowMethod("phone");
        dto.setEventContent("客户已确认下周到店检查车辆");

        assertEquals(300L, service.createFollowRecord(8L, 100L, dto));
        ArgumentCaptor<DistAfterSaleCaseEvent> captor = ArgumentCaptor.forClass(DistAfterSaleCaseEvent.class);
        verify(eventMapper).insert(captor.capture());
        assertEquals(100L, captor.getValue().getCaseId());
        assertEquals(8L, captor.getValue().getOperatorUserId());
        assertEquals("salesman_follow", captor.getValue().getEventType());
        assertEquals("phone", captor.getValue().getFollowMethod());
        assertEquals("客户已确认下周到店检查车辆", captor.getValue().getEventContent());
        verifyNoInteractions(maintenanceOrderMapper, rescueOrderMapper);
    }

    @Test
    void shouldRejectFollowRecordForAnotherSalesmansCustomer() {
        SalesmanAfterSaleMapper salesmanAfterSaleMapper = mock(SalesmanAfterSaleMapper.class);
        DistAfterSaleCaseEventMapper eventMapper = mock(DistAfterSaleCaseEventMapper.class);
        DistOrderMapper carOrderMapper = mock(DistOrderMapper.class);
        DistMaintenanceOrderMapper maintenanceOrderMapper = mock(DistMaintenanceOrderMapper.class);
        DistRescueOrderMapper rescueOrderMapper = mock(DistRescueOrderMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesmanAfterSaleService service = new SalesmanAfterSaleService(salesmanAfterSaleMapper, eventMapper,
            carOrderMapper, maintenanceOrderMapper, rescueOrderMapper, userService, storeService);

        when(userService.getById(8L)).thenReturn(activeSalesman());
        when(storeService.getById(11L)).thenReturn(activeStore());
        when(salesmanAfterSaleMapper.selectCaseByIdForSalesman(8L, 101L)).thenReturn(null);
        SalesmanAfterSaleFollowRecordCreateDTO dto = new SalesmanAfterSaleFollowRecordCreateDTO();
        dto.setEventContent("尝试访问他人客户案件");

        assertThrows(ServiceException.class, () -> service.createFollowRecord(8L, 101L, dto));
        verify(eventMapper, never()).insert(any(DistAfterSaleCaseEvent.class));
    }

    @Test
    void shouldRejectDetailWhenMaintenanceOrderBelongsToAnotherCustomer() {
        SalesmanAfterSaleMapper salesmanAfterSaleMapper = mock(SalesmanAfterSaleMapper.class);
        DistAfterSaleCaseEventMapper eventMapper = mock(DistAfterSaleCaseEventMapper.class);
        DistOrderMapper carOrderMapper = mock(DistOrderMapper.class);
        DistMaintenanceOrderMapper maintenanceOrderMapper = mock(DistMaintenanceOrderMapper.class);
        DistRescueOrderMapper rescueOrderMapper = mock(DistRescueOrderMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesmanAfterSaleService service = new SalesmanAfterSaleService(salesmanAfterSaleMapper, eventMapper,
            carOrderMapper, maintenanceOrderMapper, rescueOrderMapper, userService, storeService);

        DistAfterSaleCase afterSaleCase = new DistAfterSaleCase();
        afterSaleCase.setId(102L);
        afterSaleCase.setCarOrderId(202L);
        afterSaleCase.setUserId(9L);
        afterSaleCase.setSourceOrderType("maintenance");
        afterSaleCase.setSourceOrderId(302L);
        when(salesmanAfterSaleMapper.selectCaseByIdForSalesman(8L, 102L)).thenReturn(afterSaleCase);
        when(eventMapper.selectList(any())).thenReturn(Collections.emptyList());
        DistMaintenanceOrder maintenanceOrder = new DistMaintenanceOrder();
        maintenanceOrder.setUserId(10L);
        when(maintenanceOrderMapper.selectById(302L)).thenReturn(maintenanceOrder);

        assertThrows(ServiceException.class, () -> service.getCaseDetail(8L, 102L));
    }

    @Test
    void reminderMapperMustUseRestrictedColumnsAndActiveStatuses() throws Exception {
        String mapperXml = Files.readString(Path.of("src/main/resources/mapper/SalesmanAfterSaleMapper.xml"));

        assertEquals(false, mapperXml.contains("SELECT finance_case.*"));
        assertEquals(false, mapperXml.contains("SELECT insurance_policy.*"));
        assertEquals(true, mapperXml.contains("finance_case.status IN ('funded', 'repaying')"));
        assertEquals(true, mapperXml.contains("insurance_policy.status = 'effective'"));
    }

    private static DistUser activeSalesman() {
        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(11L);
        salesman.setUsername("salesman-8");
        salesman.setRealName("业务员八号");
        salesman.setRoleType(DistUserRoleType.SALESMAN);
        return salesman;
    }

    private static DistStore activeStore() {
        DistStore store = new DistStore();
        store.setId(11L);
        store.setStatus("0");
        return store;
    }
}
