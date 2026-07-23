package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppMineVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.service.CarOrderInfoService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.DistUserRoleService;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.service.IDistUserService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppMineServiceTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "app-mine-order"), CarOrder.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "app-mine-referral"), DistReferralRecord.class);
    }

    @Test
    void shouldFindLatestVehicleForOrderCreatorOrCustomerAndExcludeCanceledOrders() {
        IDistUserService userService = mock(IDistUserService.class);
        ICarOrderService orderService = mock(ICarOrderService.class);
        CarOrderInfoService orderInfoService = mock(CarOrderInfoService.class);
        ICarVariantService variantService = mock(ICarVariantService.class);
        ICarModelService modelService = mock(ICarModelService.class);
        IDistReferralRewardService rewardService = mock(IDistReferralRewardService.class);
        DistReferralRecordService referralRecordService = mock(DistReferralRecordService.class);
        DistUserRoleService userRoleService = mock(DistUserRoleService.class);
        IDeliveryRuleConfigService ruleConfigService = mock(IDeliveryRuleConfigService.class);
        AppMineService service = new AppMineService(userService, orderService, orderInfoService,
            variantService, modelService, rewardService, referralRecordService, userRoleService, ruleConfigService);

        DistUser owner = new DistUser().setId(42L).setUsername("owner").setRoleType(DistUserRoleType.OWNER);
        CarOrder order = new CarOrder().setId(88L).setOrderNo("ORDER-88")
            .setOrderType("new_car").setOrderStatus(CarOrderStatus.PROCESSING);
        when(userService.getById(42L)).thenReturn(owner);
        when(referralRecordService.list(any(Wrapper.class))).thenReturn(Collections.emptyList());
        when(orderService.getOne(any(Wrapper.class), eq(false))).thenReturn(order);

        AppMineVO result = service.getMineInfo(42L);

        assertEquals(88L, result.getOrderTracking().getOrderId());
        assertEquals("", result.getOrderTracking().getPaymentType());
        assertEquals("processing", result.getOrderTracking().getOrderStatus());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<CarOrder>> queryCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(orderService).getOne(queryCaptor.capture(), eq(false));
        LambdaQueryWrapper<CarOrder> query = (LambdaQueryWrapper<CarOrder>) queryCaptor.getValue();
        String sql = query.getSqlSegment();
        assertTrue(sql.contains("user_id"));
        assertTrue(sql.contains("customer_user_id"));
        assertTrue(sql.contains("order_status"));
        assertEquals(2, query.getParamNameValuePairs().values().stream()
            .filter(value -> Long.valueOf(42L).equals(value)).count());
        assertTrue(query.getParamNameValuePairs().containsValue(CarOrderStatus.CANCELED));
    }
}
