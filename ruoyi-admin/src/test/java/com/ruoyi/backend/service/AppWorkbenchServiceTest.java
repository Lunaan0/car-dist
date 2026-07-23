package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppWorkbenchVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.service.CarOrderInfoService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppWorkbenchServiceTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), "app-workbench-test"), CarOrder.class);
    }

    @Test
    void shouldOnlyAggregateBusinessDataWithExplicitSalesmanOwnership() {
        IDistUserService userService = mock(IDistUserService.class);
        ICarOrderService carOrderService = mock(ICarOrderService.class);
        CarOrderInfoService orderInfoService = mock(CarOrderInfoService.class);
        DistReferralRecordService referralRecordService = mock(DistReferralRecordService.class);
        IDistUserReminderSettingService reminderSettingService = mock(IDistUserReminderSettingService.class);
        AppWorkbenchService service = new AppWorkbenchService(
            userService, carOrderService, orderInfoService, referralRecordService, reminderSettingService);

        DistUser salesman = new DistUser();
        salesman.setId(8L);
        when(userService.getById(8L)).thenReturn(salesman);
        when(referralRecordService.countByBusinessStage(8L, "pending")).thenReturn(2);
        when(referralRecordService.list(any(Wrapper.class))).thenReturn(Collections.<DistReferralRecord>emptyList());

        CarOrder order = new CarOrder();
        order.setId(100L);
        order.setOrderStatus(CarOrderStatus.PENDING);
        order.setTotalAmount(12_300L);
        order.setCreateTime(new Date());
        when(carOrderService.count(any())).thenReturn(3L);
        when(carOrderService.list(any(Wrapper.class))).thenReturn(List.of(order));
        when(orderInfoService.list(any(Wrapper.class))).thenReturn(Collections.emptyList());
        when(reminderSettingService.getOne(any())).thenReturn(null);

        AppWorkbenchVO result = service.getWorkbench(8L);

        assertEquals(3, result.getOverview().getPendingOrderCount());
        assertEquals(2, result.getOverview().getPendingLeadCount());
        assertEquals(0, result.getOverview().getAfterSaleTodoCount());
        assertEquals(12_300L, result.getOverview().getTodayPerformanceCents());
        assertEquals("123.00", result.getOverview().getTodayPerformanceText());
        assertEquals(List.of("lead_manage", "car_order"),
            result.getShortcuts().stream().map(AppWorkbenchVO.ShortcutVO::getCode).toList());
        assertEquals(List.of("car_order"),
            result.getLatestActivities().stream().map(AppWorkbenchVO.ActivityVO::getType).toList());
        assertEquals("pending", result.getLatestActivities().get(0).getStatus());
        assertEquals("新购车订单已创建", result.getLatestActivities().get(0).getTitle());
        assertEquals("待处理", result.getLatestActivities().get(0).getStatusText());
        verify(referralRecordService).countByBusinessStage(8L, "pending");
        // 订单详情仅供提醒扫描使用，动态列表不再为展示副标题重复查询。
        verify(orderInfoService, times(1)).list(any(Wrapper.class));
    }
}
