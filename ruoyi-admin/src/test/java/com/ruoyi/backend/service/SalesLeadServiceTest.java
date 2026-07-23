package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.DistSalesLead;
import com.ruoyi.backend.entity.domain.DistSalesLeadFollowLog;
import com.ruoyi.backend.entity.domain.DistSalesLeadPlan;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.enums.SalesLeadFollowMethod;
import com.ruoyi.backend.enums.SalesLeadPlanStatus;
import com.ruoyi.backend.enums.SalesLeadStatus;
import com.ruoyi.backend.entity.dto.SalesLeadPlanExecuteDTO;
import com.ruoyi.backend.entity.dto.SalesLeadCreateDTO;
import com.ruoyi.backend.entity.dto.SalesLeadStatusUpdateDTO;
import com.ruoyi.backend.mapper.DistSalesLeadFollowLogMapper;
import com.ruoyi.backend.mapper.DistSalesLeadMapper;
import com.ruoyi.backend.mapper.DistSalesLeadPlanMapper;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.apache.ibatis.builder.MapperBuilderAssistant;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SalesLeadServiceTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "sales-lead-test");
        TableInfoHelper.initTableInfo(assistant, DistSalesLead.class);
        TableInfoHelper.initTableInfo(assistant, DistSalesLeadPlan.class);
        TableInfoHelper.initTableInfo(assistant, DistSalesLeadFollowLog.class);
    }

    @Test
    void shouldCompletePlannedFollowAndCreateNextPlan() {
        DistSalesLeadMapper leadMapper = mock(DistSalesLeadMapper.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistSalesLeadFollowLogMapper followLogMapper = mock(DistSalesLeadFollowLogMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesLeadService service = new SalesLeadService(leadMapper, planMapper, followLogMapper, userService, storeService);

        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(11L);
        salesman.setRoleType(com.ruoyi.backend.enums.DistUserRoleType.SALESMAN);
        when(userService.getById(8L)).thenReturn(salesman);
        when(storeService.getById(11L)).thenReturn(activeStore(11L));

        DistSalesLead lead = new DistSalesLead();
        lead.setId(100L);
        lead.setStoreId(11L);
        lead.setAssignedSalesmanId(8L);
        lead.setLeadStatus(SalesLeadStatus.FOLLOWING);
        when(leadMapper.selectById(100L)).thenReturn(lead);

        DistSalesLeadPlan plan = new DistSalesLeadPlan();
        plan.setId(200L);
        plan.setLeadId(100L);
        plan.setSalesmanId(8L);
        plan.setPlanStatus(SalesLeadPlanStatus.PENDING);
        plan.setFollowMethod(SalesLeadFollowMethod.PHONE);
        plan.setPlannedAt(LocalDateTime.now().minusMinutes(2));
        when(planMapper.selectOne(any(Wrapper.class))).thenReturn(plan);
        when(planMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        when(leadMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        when(followLogMapper.insert(any(DistSalesLeadFollowLog.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, DistSalesLeadFollowLog.class).setId(300L);
            return 1;
        });
        when(planMapper.insert(any(DistSalesLeadPlan.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, DistSalesLeadPlan.class).setId(201L);
            return 1;
        });

        SalesLeadPlanExecuteDTO dto = new SalesLeadPlanExecuteDTO();
        dto.setFollowContent("客户确认周末到店试驾");
        dto.setFollowedAt(LocalDateTime.now().minusMinutes(1));
        dto.setNextPlannedAt(LocalDateTime.now().plusDays(1));
        dto.setNextPlanContent("确认试驾时间");

        assertEquals(300L, service.executePlan(8L, 200L, dto));
        verify(followLogMapper).insert(any(DistSalesLeadFollowLog.class));
        verify(planMapper).insert(any(DistSalesLeadPlan.class));
    }

    @Test
    void shouldRejectExecutionWhenPlanIsNotPending() {
        DistSalesLeadMapper leadMapper = mock(DistSalesLeadMapper.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistSalesLeadFollowLogMapper followLogMapper = mock(DistSalesLeadFollowLogMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesLeadService service = new SalesLeadService(leadMapper, planMapper, followLogMapper, userService, storeService);

        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(11L);
        salesman.setRoleType(com.ruoyi.backend.enums.DistUserRoleType.SALESMAN);
        when(userService.getById(8L)).thenReturn(salesman);
        when(storeService.getById(11L)).thenReturn(activeStore(11L));
        DistSalesLead lead = new DistSalesLead();
        lead.setId(100L);
        lead.setStoreId(11L);
        lead.setAssignedSalesmanId(8L);
        lead.setLeadStatus(SalesLeadStatus.FOLLOWING);
        when(leadMapper.selectById(100L)).thenReturn(lead);
        DistSalesLeadPlan plan = new DistSalesLeadPlan();
        plan.setPlanStatus(SalesLeadPlanStatus.COMPLETED);
        when(planMapper.selectOne(any(Wrapper.class))).thenReturn(plan);

        SalesLeadPlanExecuteDTO dto = new SalesLeadPlanExecuteDTO();
        dto.setFollowContent("重复提交");

        assertThrows(ServiceException.class, () -> service.executePlan(8L, 200L, dto));
        verify(followLogMapper, never()).insert(any(DistSalesLeadFollowLog.class));
    }

    @Test
    void shouldRejectExecutionBeforeItsPlannedTime() {
        DistSalesLeadMapper leadMapper = mock(DistSalesLeadMapper.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistSalesLeadFollowLogMapper followLogMapper = mock(DistSalesLeadFollowLogMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesLeadService service = new SalesLeadService(leadMapper, planMapper, followLogMapper, userService, storeService);

        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(11L);
        salesman.setRoleType(com.ruoyi.backend.enums.DistUserRoleType.SALESMAN);
        when(userService.getById(8L)).thenReturn(salesman);
        when(storeService.getById(11L)).thenReturn(activeStore(11L));
        DistSalesLead lead = new DistSalesLead();
        lead.setId(100L);
        lead.setStoreId(11L);
        lead.setAssignedSalesmanId(8L);
        lead.setLeadStatus(SalesLeadStatus.FOLLOWING);
        when(leadMapper.selectById(100L)).thenReturn(lead);
        DistSalesLeadPlan plan = new DistSalesLeadPlan();
        plan.setPlanStatus(SalesLeadPlanStatus.PENDING);
        plan.setPlannedAt(LocalDateTime.now().plusHours(1));
        when(planMapper.selectOne(any(Wrapper.class))).thenReturn(plan);

        SalesLeadPlanExecuteDTO dto = new SalesLeadPlanExecuteDTO();
        dto.setFollowContent("提前提交执行记录");

        assertThrows(ServiceException.class, () -> service.executePlan(8L, 200L, dto));
        verify(followLogMapper, never()).insert(any(DistSalesLeadFollowLog.class));
    }

    @Test
    void shouldRejectStoreUserThatIsNotSalesman() {
        DistSalesLeadMapper leadMapper = mock(DistSalesLeadMapper.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistSalesLeadFollowLogMapper followLogMapper = mock(DistSalesLeadFollowLogMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesLeadService service = new SalesLeadService(leadMapper, planMapper, followLogMapper, userService, storeService);

        DistUser owner = new DistUser();
        owner.setId(8L);
        owner.setStoreId(11L);
        owner.setRoleType(com.ruoyi.backend.enums.DistUserRoleType.OWNER);
        when(userService.getById(8L)).thenReturn(owner);

        assertThrows(ServiceException.class, () -> service.getDetailForSalesman(8L, 100L));
        verify(leadMapper, never()).selectById(100L);
    }

    @Test
    void shouldConvertExistingInterestInsteadOfInsertingAnotherLead() {
        DistSalesLeadMapper leadMapper = mock(DistSalesLeadMapper.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistSalesLeadFollowLogMapper followLogMapper = mock(DistSalesLeadFollowLogMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesLeadService service = new SalesLeadService(leadMapper, planMapper, followLogMapper, userService, storeService);
        when(storeService.getById(11L)).thenReturn(activeStore(11L));

        DistSalesLead existingInterest = new DistSalesLead();
        existingInterest.setId(101L);
        existingInterest.setLeadStatus(SalesLeadStatus.FOLLOWING);
        existingInterest.setAssignedSalesmanId(8L);
        when(leadMapper.selectOne(any(Wrapper.class))).thenReturn(null, existingInterest);
        when(leadMapper.update(any(), any(Wrapper.class))).thenReturn(1);

        CarOrder order = new CarOrder();
        order.setId(200L);
        order.setStoreId(11L);
        order.setCustomerUserId(99L);
        DistUser customer = new DistUser();
        customer.setId(99L);
        customer.setPhone("13800000000");

        service.syncOrderedLead(order, customer);

        verify(leadMapper).update(any(), any(Wrapper.class));
        verify(leadMapper, never()).insert(any(DistSalesLead.class));
    }

    @Test
    void shouldOnlyAllowSalesmanToInvalidateOwnActiveLeadWithReason() {
        DistSalesLeadMapper leadMapper = mock(DistSalesLeadMapper.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistSalesLeadFollowLogMapper followLogMapper = mock(DistSalesLeadFollowLogMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesLeadService service = new SalesLeadService(leadMapper, planMapper, followLogMapper, userService, storeService);

        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(11L);
        salesman.setRoleType(com.ruoyi.backend.enums.DistUserRoleType.SALESMAN);
        when(userService.getById(8L)).thenReturn(salesman);
        when(storeService.getById(11L)).thenReturn(activeStore(11L));
        DistSalesLead lead = new DistSalesLead();
        lead.setId(100L);
        lead.setStoreId(11L);
        lead.setAssignedSalesmanId(8L);
        lead.setLeadStatus(SalesLeadStatus.FOLLOWING);
        when(leadMapper.selectById(100L)).thenReturn(lead);
        when(leadMapper.update(any(), any(Wrapper.class))).thenReturn(1);

        SalesLeadStatusUpdateDTO updateDTO = new SalesLeadStatusUpdateDTO();
        updateDTO.setLeadStatus(SalesLeadStatus.INVALID);
        updateDTO.setInvalidReason("客户暂不考虑购车");

        service.updateStatusForSalesman(8L, 100L, updateDTO);
        verify(leadMapper).update(any(), any(Wrapper.class));
        verify(planMapper).update(any(), any(Wrapper.class));
    }

    @Test
    void shouldRejectManualOrderedStatusAndMissingInvalidReason() {
        DistSalesLeadMapper leadMapper = mock(DistSalesLeadMapper.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistSalesLeadFollowLogMapper followLogMapper = mock(DistSalesLeadFollowLogMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesLeadService service = new SalesLeadService(leadMapper, planMapper, followLogMapper, userService, storeService);

        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(11L);
        salesman.setRoleType(com.ruoyi.backend.enums.DistUserRoleType.SALESMAN);
        when(userService.getById(8L)).thenReturn(salesman);
        when(storeService.getById(11L)).thenReturn(activeStore(11L));
        DistSalesLead lead = new DistSalesLead();
        lead.setId(100L);
        lead.setStoreId(11L);
        lead.setAssignedSalesmanId(8L);
        lead.setLeadStatus(SalesLeadStatus.FOLLOWING);
        when(leadMapper.selectById(100L)).thenReturn(lead);

        SalesLeadStatusUpdateDTO ordered = new SalesLeadStatusUpdateDTO();
        ordered.setLeadStatus(SalesLeadStatus.ORDERED);
        assertThrows(ServiceException.class, () -> service.updateStatusForSalesman(8L, 100L, ordered));

        SalesLeadStatusUpdateDTO invalidWithoutReason = new SalesLeadStatusUpdateDTO();
        invalidWithoutReason.setLeadStatus(SalesLeadStatus.INVALID);
        assertThrows(ServiceException.class, () -> service.updateStatusForSalesman(8L, 100L, invalidWithoutReason));
        verify(leadMapper, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void shouldRejectManualLeadWhenCustomerIdentityDoesNotMatchPhone() {
        DistSalesLeadMapper leadMapper = mock(DistSalesLeadMapper.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistSalesLeadFollowLogMapper followLogMapper = mock(DistSalesLeadFollowLogMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        SalesLeadService service = new SalesLeadService(leadMapper, planMapper, followLogMapper, userService, storeService);

        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(11L);
        salesman.setRoleType(com.ruoyi.backend.enums.DistUserRoleType.SALESMAN);
        when(userService.getById(8L)).thenReturn(salesman);
        when(storeService.getById(11L)).thenReturn(activeStore(11L));
        DistUser customer = new DistUser();
        customer.setId(99L);
        customer.setRoleType(com.ruoyi.backend.enums.DistUserRoleType.OWNER);
        customer.setPhone("13900009999");
        when(userService.getById(99L)).thenReturn(customer);

        SalesLeadCreateDTO dto = new SalesLeadCreateDTO();
        dto.setCustomerUserId(99L);
        dto.setCustomerName("伪造客户");
        dto.setCustomerPhone("13800000000");

        assertThrows(ServiceException.class, () -> service.createForSalesman(8L, dto));
        verify(leadMapper, never()).insert(any(DistSalesLead.class));
    }

    private static DistStore activeStore(Long storeId) {
        DistStore store = new DistStore();
        store.setId(storeId);
        store.setStatus("0");
        return store;
    }
}
