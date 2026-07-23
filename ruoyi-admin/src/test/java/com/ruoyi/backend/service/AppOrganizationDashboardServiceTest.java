package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppOrganizationDashboardVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AppOrganizationDashboardServiceTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "organization-dashboard-car-order"), CarOrder.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "organization-dashboard-store"), DistStore.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "organization-dashboard-income"), DistReferralIncomeDetail.class);
    }

    @Test
    void shouldAggregateStoreMembersValidOrdersAndCurrentUserIncome() {
        Fixtures fixtures = new Fixtures();
        DistUser storeManager = user(10L, DistUserRoleType.STORE, null, 100L, "中心门店");
        DistUser colleague = user(11L, DistUserRoleType.SALESMAN, 10L, 100L, "门店业务员");
        DistUser outsider = user(12L, DistUserRoleType.SALESMAN, 20L, 200L, "其他门店业务员");
        when(fixtures.userService.getById(10L)).thenReturn(storeManager);
        when(fixtures.userService.list()).thenReturn(List.of(storeManager, colleague, outsider));
        when(fixtures.storeService.getById(100L)).thenReturn(new DistStore().setId(100L).setStoreName("杭州中心门店"));

        CarOrder pending = order(1L, CarOrderStatus.PENDING, 12_300L);
        CarOrder completed = order(2L, CarOrderStatus.COMPLETED, 45_600L);
        CarOrder cancelled = order(3L, CarOrderStatus.CANCELED, 99_900L);
        when(fixtures.carOrderService.list(any(Wrapper.class))).thenReturn(List.of(pending, completed, cancelled));

        DistReferralIncomeDetail available = income(500L, "available");
        DistReferralIncomeDetail cancelledIncome = income(800L, "cancelled");
        when(fixtures.incomeService.list(any(Wrapper.class))).thenReturn(List.of(available, cancelledIncome));

        AppOrganizationDashboardVO result = fixtures.service.getDashboard(10L);

        assertEquals("杭州中心门店", result.getScopeName());
        assertEquals(1, result.getOverview().getMemberCount());
        assertEquals(1, result.getOverview().getStoreCount());
        assertEquals(2, result.getOverview().getOrderCount());
        assertEquals(1, result.getOverview().getCompletedOrderCount());
        assertEquals(57_900L, result.getOverview().getSalesAmountCents());
        assertEquals(500L, result.getOverview().getIncomeAmountCents());
        assertEquals(List.of(11L), result.getOrganizations().stream()
            .map(AppOrganizationDashboardVO.OrganizationItemVO::getUserId).toList());
    }

    @Test
    void shouldResolveDistrictAgentStoresByAgentOwnershipField() {
        Fixtures fixtures = new Fixtures();
        DistUser agent = user(20L, DistUserRoleType.DISTRICT_AGENT, null, null, "西湖区代理");
        agent.setDistrictName("西湖区");
        DistUser directStore = user(21L, DistUserRoleType.STORE, 20L, 101L, "直营网点");
        DistUser indirectSalesman = user(22L, DistUserRoleType.SALESMAN, 21L, 101L, "业务员");
        when(fixtures.userService.getById(20L)).thenReturn(agent);
        when(fixtures.userService.list()).thenReturn(List.of(agent, directStore, indirectSalesman));
        when(fixtures.treeService.listDescendantIds(20L, List.of(agent, directStore, indirectSalesman)))
            .thenReturn(Set.of(21L, 22L));
        when(fixtures.storeService.list(any(Wrapper.class))).thenReturn(List.of(
            new DistStore().setId(101L).setDistrictAgentId(20L),
            new DistStore().setId(102L).setDistrictAgentId(20L)));
        when(fixtures.carOrderService.list(any(Wrapper.class))).thenReturn(Collections.emptyList());
        when(fixtures.incomeService.list(any(Wrapper.class))).thenReturn(Collections.emptyList());

        AppOrganizationDashboardVO result = fixtures.service.getDashboard(20L);

        assertEquals("西湖区", result.getScopeName());
        assertEquals(2, result.getOverview().getMemberCount());
        assertEquals(2, result.getOverview().getStoreCount());
        assertEquals(List.of(21L), result.getOrganizations().stream()
            .map(AppOrganizationDashboardVO.OrganizationItemVO::getUserId).toList());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<DistStore>> storeQuery = ArgumentCaptor.forClass(Wrapper.class);
        verify(fixtures.storeService).list(storeQuery.capture());
        LambdaQueryWrapper<DistStore> wrapper = (LambdaQueryWrapper<DistStore>) storeQuery.getValue();
        assertTrue(wrapper.getSqlSegment().contains("district_agent_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(20L));
    }

    @Test
    void shouldRejectRolesWithoutOrganizationScope() {
        Fixtures fixtures = new Fixtures();
        when(fixtures.userService.getById(30L))
            .thenReturn(user(30L, DistUserRoleType.SALESMAN, null, null, "业务员"));

        assertThrows(ServiceException.class, () -> fixtures.service.getDashboard(30L));

        verifyNoInteractions(fixtures.storeService, fixtures.treeService,
            fixtures.carOrderService, fixtures.incomeService);
    }

    private static DistUser user(Long id, DistUserRoleType roleType, Long parentId, Long storeId, String realName) {
        return new DistUser().setId(id).setRoleType(roleType).setParentId(parentId)
            .setStoreId(storeId).setRealName(realName).setStatus(false);
    }

    private static CarOrder order(Long id, CarOrderStatus status, Long totalAmount) {
        CarOrder order = new CarOrder().setId(id).setOrderNo("ORDER-" + id)
            .setOrderStatus(status).setTotalAmount(totalAmount);
        order.setCreateTime(new Date());
        return order;
    }

    private static DistReferralIncomeDetail income(Long amountCents, String status) {
        DistReferralIncomeDetail income = new DistReferralIncomeDetail()
            .setAmountCents(amountCents).setIncomeStatus(status);
        income.setCreateTime(new Date());
        return income;
    }

    private static final class Fixtures {
        private final IDistUserService userService = mock(IDistUserService.class);
        private final IDistStoreService storeService = mock(IDistStoreService.class);
        private final IDistOrganizationTreeService treeService = mock(IDistOrganizationTreeService.class);
        private final ICarOrderService carOrderService = mock(ICarOrderService.class);
        private final DistReferralIncomeDetailService incomeService = mock(DistReferralIncomeDetailService.class);
        private final AppOrganizationDashboardService service = new AppOrganizationDashboardService(
            userService, storeService, treeService, carOrderService, incomeService);
    }
}
