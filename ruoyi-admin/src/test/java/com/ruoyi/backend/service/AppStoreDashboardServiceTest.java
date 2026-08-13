package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistOwnerSalesmanAttribution;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistSalesLeadPlan;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppStoreDetailUpdateDTO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeVO;
import com.ruoyi.backend.entity.vo.AppStoreDetailVO;
import com.ruoyi.backend.entity.vo.AppStoreDashboardVO;
import com.ruoyi.backend.entity.vo.AppStorePerformanceRankVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOwnerSalesmanAttributionMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistSalesLeadPlanMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.StoreNotificationMapper;
import com.ruoyi.common.exception.ServiceException;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppStoreDashboardServiceTest {

    @Test
    void shouldAggregateAllStoreOrderTypesAndStoreCommissionOnHome() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        ICarOrderService orderService = mock(ICarOrderService.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        DistAccessoryOrderMapper accessoryOrderMapper = mock(DistAccessoryOrderMapper.class);
        DistFinanceLedgerMapper financeLedgerMapper = mock(DistFinanceLedgerMapper.class);
        DistMaintenanceOrderMapper maintenanceOrderMapper = mock(DistMaintenanceOrderMapper.class);
        DistOwnerSalesmanAttributionMapper attributionMapper = mock(DistOwnerSalesmanAttributionMapper.class);
        DistRescueOrderMapper rescueOrderMapper = mock(DistRescueOrderMapper.class);
        AppStoreDashboardService service = new AppStoreDashboardService(userService, storeService, orderService,
            mock(DistReferralIncomeDetailService.class), planMapper, mock(AppTokenService.class), accessoryOrderMapper,
            mock(DistAfterSaleCaseMapper.class), financeLedgerMapper, maintenanceOrderMapper, attributionMapper, rescueOrderMapper,
            mock(DistServiceTechnicianMapper.class), mock(StoreNotificationMapper.class));

        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(storeService.getById(1L)).thenReturn(store(1L));
        DistUser storeBeneficiary = user(5L, 1L, DistUserRoleType.STORE);
        storeBeneficiary.setLevel(DistUserLevel.STORE);
        when(userService.list(any(LambdaQueryWrapper.class))).thenReturn(List.of(storeBeneficiary));

        Date now = new Date();
        CarOrder carOrder = new CarOrder();
        carOrder.setUserId(10L);
        carOrder.setCustomerUserId(10L);
        carOrder.setReferrerUserId(7L);
        carOrder.setOrderStatus(CarOrderStatus.COMPLETED);
        carOrder.setCreateTime(now);
        when(orderService.list(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(carOrder), List.of(carOrder), Collections.emptyList());

        DistAccessoryOrder accessoryOrder = new DistAccessoryOrder();
        accessoryOrder.setUserId(11L);
        accessoryOrder.setOrderStatus(3);
        accessoryOrder.setCreateTime(now);
        when(accessoryOrderMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(accessoryOrder), List.of(accessoryOrder), Collections.emptyList());

        DistMaintenanceOrder maintenanceOrder = new DistMaintenanceOrder();
        maintenanceOrder.setUserId(12L);
        maintenanceOrder.setOrderStatus("3");
        maintenanceOrder.setCreateTime(now);
        when(maintenanceOrderMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(maintenanceOrder), List.of(maintenanceOrder), Collections.emptyList());

        DistRescueOrder rescueOrder = new DistRescueOrder();
        rescueOrder.setUserId(13L);
        rescueOrder.setOrderStatus("3");
        rescueOrder.setCreateTime(now);
        when(rescueOrderMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(rescueOrder), List.of(rescueOrder), Collections.emptyList());

        DistOwnerSalesmanAttribution referredCustomer = new DistOwnerSalesmanAttribution();
        referredCustomer.setOwnerUserId(12L);
        referredCustomer.setSalesmanUserId(7L);
        referredCustomer.setPermanent(true);
        when(attributionMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(referredCustomer));

        DistFinanceLedger commission = new DistFinanceLedger();
        commission.setAmountCents(12_345L);
        when(financeLedgerMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(commission));
        when(financeLedgerMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        DistSalesLeadPlan firstPlan = new DistSalesLeadPlan();
        firstPlan.setLeadId(10L);
        DistSalesLeadPlan duplicatedLeadPlan = new DistSalesLeadPlan();
        duplicatedLeadPlan.setLeadId(10L);
        DistSalesLeadPlan secondPlan = new DistSalesLeadPlan();
        secondPlan.setLeadId(11L);
        when(planMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(firstPlan, duplicatedLeadPlan, secondPlan));
        when(maintenanceOrderMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(2L);
        when(rescueOrderMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        AppStoreDashboardVO result = service.getHome(100L, "today");

        assertEquals(4, result.getOverview().getOrderCount());
        assertEquals(1, result.getOverview().getDealCount());
        assertEquals(4, result.getOverview().getVisitorCount());
        assertEquals(2, result.getOverview().getReferralDealCount());
        assertEquals(4, result.getOverview().getNewCustomerCount());
        assertEquals(12_345L, result.getOverview().getCommissionCents());
        assertEquals(2, result.getTodo().getPendingCustomerCount());
        assertEquals(3, result.getTodo().getPendingWorkOrderCount());
        assertEquals(1, result.getTodo().getPendingReconciliationCount());
        assertEquals(4, result.getTrends().get(6).getOrderCount());
    }

    @Test
    void shouldMarkOnlyRequestedNotificationCategoryAsRead() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        StoreNotificationMapper notificationMapper = mock(StoreNotificationMapper.class);
        AppStoreDashboardService service = new AppStoreDashboardService(userService, storeService,
            mock(ICarOrderService.class), mock(DistReferralIncomeDetailService.class), mock(DistSalesLeadPlanMapper.class),
            mock(AppTokenService.class), mock(DistAccessoryOrderMapper.class), mock(DistAfterSaleCaseMapper.class),
            mock(DistFinanceLedgerMapper.class), mock(DistMaintenanceOrderMapper.class),
            mock(DistOwnerSalesmanAttributionMapper.class), mock(DistRescueOrderMapper.class), mock(DistServiceTechnicianMapper.class),
            notificationMapper);
        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(storeService.getById(1L)).thenReturn(store(1L));

        service.markNotificationCategoryRead(100L, "finance");

        verify(notificationMapper).markCategoryRead(eq(100L), eq("finance"), eq(null));
    }

    @Test
    void shouldRejectAllCategoryWhenMarkingNotificationsRead() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        AppStoreDashboardService service = service(userService, storeService);
        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(storeService.getById(1L)).thenReturn(store(1L));

        assertThrows(ServiceException.class, () -> service.markNotificationCategoryRead(100L, "all"));
    }

    @Test
    void shouldReturnWhitelistedStoreDetailForCurrentManagerStore() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        AppStoreDashboardService service = service(userService, storeService);

        DistUser manager = user(100L, 1L, DistUserRoleType.STORE);
        DistStore store = store(1L);
        store.setStoreName("原始门店名");
        store.setLocation("原始地址");
        when(userService.getById(100L)).thenReturn(manager);
        when(storeService.getById(1L)).thenReturn(store);

        AppStoreDetailVO result = service.getStoreDetail(100L);

        assertEquals("原始门店名", result.getStoreName());
        assertEquals("原始地址", result.getLocation());
    }

    @Test
    void shouldReturnWhitelistedStoreMembersWithMaskedPhone() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        AppStoreDashboardService service = service(userService, storeService);

        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(storeService.getById(1L)).thenReturn(store(1L));
        DistUser member = user(10L, 1L, DistUserRoleType.SALESMAN);
        member.setPhone("13800138000");
        when(userService.list(any(LambdaQueryWrapper.class))).thenReturn(List.of(member));

        List<AppStoreEmployeeVO> result = service.listStoreMembers(100L);

        assertEquals(1, result.size());
        assertEquals("138****8000", result.get(0).getPhone());
        assertEquals(10L, result.get(0).getUserId());
    }

    @Test
    void shouldIncludeActiveEmployeesWithoutCompletedOrdersInPerformanceRank() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        ICarOrderService orderService = mock(ICarOrderService.class);
        AppStoreDashboardService service = new AppStoreDashboardService(userService, storeService, orderService,
            mock(DistReferralIncomeDetailService.class), mock(DistSalesLeadPlanMapper.class), mock(AppTokenService.class),
            mock(DistAccessoryOrderMapper.class), mock(DistAfterSaleCaseMapper.class), mock(DistFinanceLedgerMapper.class),
            mock(DistMaintenanceOrderMapper.class), mock(DistOwnerSalesmanAttributionMapper.class),
            mock(DistRescueOrderMapper.class), mock(DistServiceTechnicianMapper.class), mock(StoreNotificationMapper.class));

        DistUser topSalesman = user(10L, 1L, DistUserRoleType.SALESMAN);
        topSalesman.setRealName("张伟");
        DistUser zeroSalesman = user(11L, 1L, DistUserRoleType.SALESMAN);
        zeroSalesman.setRealName("李静");
        DistUser zeroSalesman2 = user(12L, 1L, DistUserRoleType.SALESMAN);
        zeroSalesman2.setRealName("王强");
        DistUser zeroSalesman3 = user(13L, 1L, DistUserRoleType.SALESMAN);
        zeroSalesman3.setRealName("赵敏");
        DistUser zeroSalesman4 = user(14L, 1L, DistUserRoleType.SALESMAN);
        zeroSalesman4.setRealName("陈晨");
        // 第六名零业绩在职人员用于验证榜单始终只保留前五名，而不是无限展示人员列表。
        DistUser sixthSalesman = user(15L, 1L, DistUserRoleType.SALESMAN);
        sixthSalesman.setRealName("孙磊");
        DistUser pendingSalesman = user(16L, 1L, DistUserRoleType.SALESMAN);
        pendingSalesman.setJobStatus("pending");
        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(storeService.getById(1L)).thenReturn(store(1L));
        when(userService.list(any(LambdaQueryWrapper.class))).thenReturn(List.of(topSalesman, zeroSalesman,
            zeroSalesman2, zeroSalesman3, zeroSalesman4, sixthSalesman, pendingSalesman));
        when(orderService.list(any(LambdaQueryWrapper.class))).thenReturn(List.of(order(1L, 10L, 999L, 28_560L)));

        List<AppStorePerformanceRankVO> result = service.getPerformanceRank(100L);

        assertEquals(5, result.size());
        assertEquals("张伟", result.get(0).getName());
        assertEquals(1, result.get(0).getDealCount());
        assertEquals(28_560L, result.get(0).getAmountCents());
        assertEquals("李静", result.get(1).getName());
        assertEquals(0, result.get(1).getDealCount());
        assertEquals(0L, result.get(1).getAmountCents());
        assertEquals("王强", result.get(2).getName());
        assertEquals("赵敏", result.get(3).getName());
        assertEquals("陈晨", result.get(4).getName());
    }

    @Test
    void shouldRejectRawMemberDetailOutsideCurrentStore() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        AppStoreDashboardService service = service(userService, storeService);

        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(storeService.getById(1L)).thenReturn(store(1L));
        when(userService.getById(10L)).thenReturn(user(10L, 2L, DistUserRoleType.SALESMAN));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getStoreMember(100L, 10L));

        assertEquals("人员不存在或不属于当前门店", ex.getMessage());
    }

    @Test
    void shouldReturnWhitelistedMemberDetailForCurrentStore() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        AppStoreDashboardService service = service(userService, storeService);

        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(storeService.getById(1L)).thenReturn(store(1L));
        DistUser member = user(10L, 1L, DistUserRoleType.SALESMAN);
        member.setPhone("13800138000");
        member.setJobStatus("suspended");
        when(userService.getById(10L)).thenReturn(member);

        AppStoreEmployeeVO result = service.getStoreMember(100L, 10L);

        assertEquals(10L, result.getUserId());
        assertEquals("138****8000", result.getPhone());
    }

    @Test
    void shouldOnlyUpdateAllowedStoreFieldsFromApp() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        AppStoreDashboardService service = service(userService, storeService);

        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(storeService.getById(1L)).thenReturn(store(1L));
        when(storeService.updateById(any(DistStore.class))).thenReturn(true);
        AppStoreDetailUpdateDTO request = new AppStoreDetailUpdateDTO();
        request.setStoreName("新门店名");
        request.setLocation("新地址");
        request.setRemark("新备注");

        service.updateStoreDetail(100L, request);

        ArgumentCaptor<DistStore> captor = ArgumentCaptor.forClass(DistStore.class);
        verify(storeService).updateById(captor.capture());
        DistStore update = captor.getValue();
        assertEquals(1L, update.getId());
        assertEquals("新门店名", update.getStoreName());
        assertEquals("新地址", update.getLocation());
        assertEquals("新备注", update.getRemark());
        assertNull(update.getStatus());
        assertNull(update.getContractNo());
    }

    @Test
    void shouldOnlyAggregateOrdersAssignedToRequestedSalesman() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        ICarOrderService orderService = mock(ICarOrderService.class);
        DistReferralIncomeDetailService incomeDetailService = mock(DistReferralIncomeDetailService.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        AppTokenService tokenService = mock(AppTokenService.class);
        DistAccessoryOrderMapper accessoryOrderMapper = mock(DistAccessoryOrderMapper.class);
        DistAfterSaleCaseMapper afterSaleCaseMapper = mock(DistAfterSaleCaseMapper.class);
        DistMaintenanceOrderMapper maintenanceOrderMapper = mock(DistMaintenanceOrderMapper.class);
        DistRescueOrderMapper rescueOrderMapper = mock(DistRescueOrderMapper.class);
        DistServiceTechnicianMapper technicianMapper = mock(DistServiceTechnicianMapper.class);

        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(userService.getById(10L)).thenReturn(user(10L, 1L, DistUserRoleType.SALESMAN));
        DistStore store = new DistStore();
        store.setId(1L);
        store.setStatus("0");
        when(storeService.getById(1L)).thenReturn(store);
        when(orderService.list(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            order(1L, 10L, 999L, 12_500L),
            // 下单账号是当前业务员，但订单归属属于另一名业务员，不能计入当前人员业绩。
            order(2L, 11L, 10L, 99_999L)));
        when(incomeDetailService.list(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        // 服务类订单均返回空列表，验证默认零值行为。
        when(accessoryOrderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.emptyList());
        when(afterSaleCaseMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.emptyList());
        when(maintenanceOrderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.emptyList());
        when(rescueOrderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.emptyList());
        when(technicianMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.emptyList());

        AppStoreDashboardService service = new AppStoreDashboardService(userService, storeService, orderService,
            incomeDetailService, planMapper, tokenService,
            accessoryOrderMapper, afterSaleCaseMapper, mock(DistFinanceLedgerMapper.class), maintenanceOrderMapper,
            mock(DistOwnerSalesmanAttributionMapper.class), rescueOrderMapper, technicianMapper,
            mock(StoreNotificationMapper.class));

        AppStoreEmployeeVO result = service.getEmployee(100L, 10L);

        assertEquals(1, result.getOrderCount());
        assertEquals(1, result.getDealCount());
        assertEquals(12_500L, result.getSalesAmountCents());
        // 服务类订单在无数据时应返回零值。
        assertEquals(0, result.getAccessoryOrderCount());
        assertEquals(0, result.getAfterSaleOrderCount());
        assertEquals(0, result.getHomeServiceCount());
        assertEquals(0, result.getRescueOrderCount());
    }

    @Test
    void shouldReturnSalesmanSpecificServiceOrderCounts() {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        ICarOrderService orderService = mock(ICarOrderService.class);
        DistReferralIncomeDetailService incomeDetailService = mock(DistReferralIncomeDetailService.class);
        DistSalesLeadPlanMapper planMapper = mock(DistSalesLeadPlanMapper.class);
        AppTokenService tokenService = mock(AppTokenService.class);
        DistAccessoryOrderMapper accessoryOrderMapper = mock(DistAccessoryOrderMapper.class);
        DistAfterSaleCaseMapper afterSaleCaseMapper = mock(DistAfterSaleCaseMapper.class);
        DistMaintenanceOrderMapper maintenanceOrderMapper = mock(DistMaintenanceOrderMapper.class);
        DistRescueOrderMapper rescueOrderMapper = mock(DistRescueOrderMapper.class);
        DistServiceTechnicianMapper technicianMapper = mock(DistServiceTechnicianMapper.class);

        when(userService.getById(100L)).thenReturn(user(100L, 1L, DistUserRoleType.STORE));
        when(userService.getById(10L)).thenReturn(user(10L, 1L, DistUserRoleType.SALESMAN));
        when(userService.getById(11L)).thenReturn(user(11L, 1L, DistUserRoleType.SALESMAN));
        DistStore store = new DistStore();
        store.setId(1L);
        store.setStatus("0");
        when(storeService.getById(1L)).thenReturn(store);
        when(orderService.list(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            // 业务员10的购车订单
            order(1L, 10L, 999L, 12_500L),
            // 业务员11的购车订单
            order(2L, 11L, 888L, 20_000L)));
        when(incomeDetailService.list(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        // 配件订单：业务员10有2单，业务员11有3单
        when(accessoryOrderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            accessoryOrder(1L, 10L), accessoryOrder(2L, 10L),
            accessoryOrder(3L, 11L), accessoryOrder(4L, 11L), accessoryOrder(5L, 11L)));

        // 售后工单：关联购车订单1（归属业务员10）有1个，关联购车订单2（归属业务员11）有2个
        when(afterSaleCaseMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            afterSaleCase(1L, 1L), afterSaleCase(2L, 2L), afterSaleCase(3L, 2L)));

        // 技师映射：technicianId=1 → userId=10（业务员10），technicianId=2 → userId=11（业务员11）
        when(technicianMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            technician(1L, 10L), technician(2L, 11L)));

        // 上门维保：technicianId=1（业务员10）有1单，technicianId=2（业务员11）有0单
        when(maintenanceOrderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            maintenanceOrder(1L, 1L)));

        // 救援工单：technicianId=2（业务员11）有1单
        when(rescueOrderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            rescueOrder(1L, 2L)));

        AppStoreDashboardService service = new AppStoreDashboardService(userService, storeService, orderService,
            incomeDetailService, planMapper, tokenService,
            accessoryOrderMapper, afterSaleCaseMapper, mock(DistFinanceLedgerMapper.class), maintenanceOrderMapper,
            mock(DistOwnerSalesmanAttributionMapper.class), rescueOrderMapper, technicianMapper,
            mock(StoreNotificationMapper.class));

        // 验证业务员10的数据
        AppStoreEmployeeVO salesman10 = service.getEmployee(100L, 10L);
        assertEquals(1, salesman10.getOrderCount());
        assertEquals(2, salesman10.getAccessoryOrderCount());
        assertEquals(1, salesman10.getAfterSaleOrderCount());
        assertEquals(1, salesman10.getHomeServiceCount());
        assertEquals(0, salesman10.getRescueOrderCount());

        // 验证业务员11的数据
        AppStoreEmployeeVO salesman11 = service.getEmployee(100L, 11L);
        assertEquals(1, salesman11.getOrderCount());
        assertEquals(3, salesman11.getAccessoryOrderCount());
        assertEquals(2, salesman11.getAfterSaleOrderCount());
        assertEquals(0, salesman11.getHomeServiceCount());
        assertEquals(1, salesman11.getRescueOrderCount());
    }

    private DistUser user(Long id, Long storeId, DistUserRoleType roleType) {
        DistUser user = new DistUser();
        user.setId(id);
        user.setStoreId(storeId);
        user.setRoleType(roleType);
        user.setRealName("test");
        return user;
    }

    private DistStore store(Long id) {
        DistStore store = new DistStore();
        store.setId(id);
        store.setStatus("0");
        return store;
    }

    private AppStoreDashboardService service(IDistUserService userService, IDistStoreService storeService) {
        return new AppStoreDashboardService(userService, storeService, mock(ICarOrderService.class),
            mock(DistReferralIncomeDetailService.class), mock(DistSalesLeadPlanMapper.class), mock(AppTokenService.class),
            mock(DistAccessoryOrderMapper.class), mock(DistAfterSaleCaseMapper.class), mock(DistFinanceLedgerMapper.class),
            mock(DistMaintenanceOrderMapper.class), mock(DistOwnerSalesmanAttributionMapper.class),
            mock(DistRescueOrderMapper.class), mock(DistServiceTechnicianMapper.class), mock(StoreNotificationMapper.class));
    }

    private CarOrder order(Long id, Long referrerUserId, Long userId, Long totalAmount) {
        CarOrder order = new CarOrder();
        order.setId(id);
        order.setReferrerUserId(referrerUserId);
        order.setUserId(userId);
        order.setOrderStatus(CarOrderStatus.COMPLETED);
        order.setTotalAmount(totalAmount);
        return order;
    }

    private DistAccessoryOrder accessoryOrder(Long id, Long salesmanId) {
        DistAccessoryOrder order = new DistAccessoryOrder();
        order.setId(id);
        order.setSalesmanId(salesmanId);
        order.setStoreId(1L);
        return order;
    }

    private DistAfterSaleCase afterSaleCase(Long id, Long carOrderId) {
        DistAfterSaleCase c = new DistAfterSaleCase();
        c.setId(id);
        c.setCarOrderId(carOrderId);
        return c;
    }

    private DistServiceTechnician technician(Long id, Long userId) {
        DistServiceTechnician t = new DistServiceTechnician();
        t.setId(id);
        t.setUserId(userId);
        return t;
    }

    private DistMaintenanceOrder maintenanceOrder(Long id, Long technicianId) {
        DistMaintenanceOrder o = new DistMaintenanceOrder();
        o.setId(id);
        o.setTechnicianId(technicianId);
        return o;
    }

    private DistRescueOrder rescueOrder(Long id, Long technicianId) {
        DistRescueOrder o = new DistRescueOrder();
        o.setId(id);
        o.setTechnicianId(technicianId);
        return o;
    }
}
