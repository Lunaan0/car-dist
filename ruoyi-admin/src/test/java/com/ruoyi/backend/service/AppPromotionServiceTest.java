package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistPromotionEvent;
import com.ruoyi.backend.entity.domain.DistPromotionLink;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.vo.AppPromotionOverviewVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistPromotionEventMapper;
import com.ruoyi.backend.mapper.DistPromotionLinkMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppPromotionServiceTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        initializeTableInfo(configuration, DistPromotionLink.class, "promotion-link");
        initializeTableInfo(configuration, DistPromotionEvent.class, "promotion-event");
        initializeTableInfo(configuration, DistReferralRecord.class, "promotion-referral");
        initializeTableInfo(configuration, CarOrder.class, "promotion-order");
        initializeTableInfo(configuration, DistUser.class, "promotion-user");
        initializeTableInfo(configuration, DistStore.class, "promotion-store");
    }

    private static void initializeTableInfo(MybatisConfiguration configuration, Class<?> entityType, String resource) {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, resource), entityType);
    }

    @Test
    void shouldNotDuplicateOverviewTotalsWhenCustomerBindsMultipleChannels() {
        DistPromotionLinkMapper linkMapper = mock(DistPromotionLinkMapper.class);
        DistPromotionEventMapper eventMapper = mock(DistPromotionEventMapper.class);
        DistReferralRecordMapper referralMapper = mock(DistReferralRecordMapper.class);
        DistUserMapper userMapper = mock(DistUserMapper.class);
        DistOrderMapper orderMapper = mock(DistOrderMapper.class);
        IDistUserService distUserService = mock(IDistUserService.class);
        RedisCache redisCache = mock(RedisCache.class);
        OwnerSalesmanAttributionService attributionService = mock(OwnerSalesmanAttributionService.class);
        AppPromotionService service = new AppPromotionService(
            linkMapper, eventMapper, referralMapper, userMapper, orderMapper, distUserService, redisCache,
            attributionService);

        DistUser promoter = new DistUser()
            .setId(10L)
            .setRoleType(DistUserRoleType.SALESMAN)
            .setStatus(false)
            .setPromotionCode("SALE10");
        when(userMapper.selectById(10L)).thenReturn(promoter);

        List<DistPromotionLink> links = new ArrayList<>(List.of(
            link(1L, "wechat_scan"),
            link(2L, "moments"),
            link(3L, "poster"),
            link(4L, "sea_share"),
            link(5L, "other")
        ));
        when(linkMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(links);

        DistPromotionEvent wechatBind = bindEvent(1L, 20L);
        DistPromotionEvent momentsBind = bindEvent(2L, 20L);
        when(eventMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(), List.of(wechatBind, momentsBind));

        DistReferralRecord referral = new DistReferralRecord()
            .setReferrerId(10L)
            .setBindUserId(20L)
            .setTotalBonusCents(5_000L)
            .setBindTime(LocalDateTime.now());
        when(referralMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(referral));
        when(orderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            new CarOrder().setCustomerUserId(20L)
        ));

        AppPromotionOverviewVO result = service.getOverview(10L, 7);

        assertEquals(1L, result.getBoundCustomerCount());
        assertEquals(1L, result.getCompletedOrders());
        assertEquals(5_000L, result.getExpectedCommissionCents());
        assertEquals(1L, result.getChannels().get(0).getCompletedOrderCount());
        assertEquals(1L, result.getChannels().get(1).getCompletedOrderCount());
        verify(orderMapper).selectList(any(LambdaQueryWrapper.class));
    }

    @Test
    void shouldGeneratePromotionCodeForLegacySalesmanWhenLoadingOverview() {
        DistPromotionLinkMapper linkMapper = mock(DistPromotionLinkMapper.class);
        DistPromotionEventMapper eventMapper = mock(DistPromotionEventMapper.class);
        DistReferralRecordMapper referralMapper = mock(DistReferralRecordMapper.class);
        DistUserMapper userMapper = mock(DistUserMapper.class);
        IDistUserService distUserService = mock(IDistUserService.class);
        AppPromotionService service = new AppPromotionService(
            linkMapper, eventMapper, referralMapper, userMapper, mock(DistOrderMapper.class),
            distUserService, mock(RedisCache.class), mock(OwnerSalesmanAttributionService.class));

        DistUser promoter = new DistUser()
            .setId(10L)
            .setRoleType(DistUserRoleType.SALESMAN)
            .setStatus(false);
        when(userMapper.selectById(10L)).thenReturn(promoter);
        when(distUserService.generatePromotionCode()).thenReturn("LCABC123");
        when(userMapper.update(any(), any())).thenReturn(1);

        List<DistPromotionLink> links = List.of(
            link(1L, "wechat_scan"), link(2L, "moments"), link(3L, "poster"),
            link(4L, "sea_share"), link(5L, "other"));
        when(linkMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(), links);
        when(eventMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(referralMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        AppPromotionOverviewVO result = service.getOverview(10L, 1);

        assertEquals("LCABC123", result.getPromotionCode());
        verify(distUserService).generatePromotionCode();
        verify(userMapper).update(any(), any());
    }

    @Test
    void shouldDelegatePromotionBindingInsideServiceBoundary() {
        IDistUserService distUserService = mock(IDistUserService.class);
        RedisCache redisCache = mock(RedisCache.class);
        OwnerSalesmanAttributionService attributionService = mock(OwnerSalesmanAttributionService.class);
        when(redisCache.setCacheObjectIfAbsent(anyString(), any(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        AppPromotionService service = new AppPromotionService(
            mock(DistPromotionLinkMapper.class), mock(DistPromotionEventMapper.class),
            mock(DistReferralRecordMapper.class), mock(DistUserMapper.class),
            mock(DistOrderMapper.class), distUserService, redisCache, attributionService);

        service.bindPromoter(20L, "SALE10", null);

        verify(distUserService).bindPromoter(20L, "SALE10");
    }

    @Test
    void shouldBindOwnerSalesmanAttributionFromActualDirectReferrer() {
        IDistUserService distUserService = mock(IDistUserService.class);
        RedisCache redisCache = mock(RedisCache.class);
        OwnerSalesmanAttributionService attributionService = mock(OwnerSalesmanAttributionService.class);
        when(redisCache.setCacheObjectIfAbsent(anyString(), any(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(distUserService.getById(20L)).thenReturn(new DistUser()
            .setId(20L).setRoleType(DistUserRoleType.OWNER).setReferrerId(15L));
        AppPromotionService service = new AppPromotionService(
            mock(DistPromotionLinkMapper.class), mock(DistPromotionEventMapper.class),
            mock(DistReferralRecordMapper.class), mock(DistUserMapper.class),
            mock(DistOrderMapper.class), distUserService, redisCache, attributionService);

        service.bindPromoter(20L, "OWNER15", null);

        verify(attributionService).bindFromPromoter(20L, 15L);
    }

    @Test
    void shouldOnlyReturnCurrentStoreManagerPromotionData() {
        DistPromotionLinkMapper linkMapper = mock(DistPromotionLinkMapper.class);
        DistPromotionEventMapper eventMapper = mock(DistPromotionEventMapper.class);
        DistReferralRecordMapper referralMapper = mock(DistReferralRecordMapper.class);
        DistUserMapper userMapper = mock(DistUserMapper.class);
        DistOrderMapper orderMapper = mock(DistOrderMapper.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        AppStoreDashboardService storeDashboardService = mock(AppStoreDashboardService.class);
        AppPromotionService service = new AppPromotionService(linkMapper, eventMapper, referralMapper, userMapper,
            orderMapper, mock(IDistUserService.class), mock(RedisCache.class),
            mock(OwnerSalesmanAttributionService.class), new com.ruoyi.backend.config.PromotionProperties(), storeService,
            storeDashboardService);

        DistUser manager = new DistUser().setId(100L).setStoreId(1L).setStatus(false)
            .setRoleType(DistUserRoleType.STORE).setPromotionCode("STORE100");
        DistStore store = new DistStore();
        store.setId(1L);
        store.setStatus("0");
        when(userMapper.selectById(100L)).thenReturn(manager);
        when(storeService.getById(1L)).thenReturn(store);
        when(storeDashboardService.getPromotionTotals(100L))
            .thenReturn(new AppStoreDashboardService.StorePromotionTotals(1L, 5_000L));
        when(linkMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            storeLink(1L, "wechat_scan"), storeLink(2L, "moments"), storeLink(3L, "poster"),
            storeLink(4L, "sea_share"), storeLink(5L, "other")));
        when(eventMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(
            List.of(new DistPromotionEvent().setPromotionLinkId(1L).setEventType("visit")),
            List.of(bindEvent(1L, 200L)));
        when(referralMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            new DistReferralRecord().setReferrerId(100L).setBindUserId(200L)
                .setBindTime(LocalDateTime.now()).setTotalBonusCents(5_000L)));
        when(orderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            new CarOrder().setCustomerUserId(200L)));

        AppPromotionOverviewVO result = service.getStoreOverview(100L, 1);

        assertEquals("STORE100", result.getPromotionCode());
        assertEquals(1L, result.getPromotionVisits());
        assertEquals(1L, result.getCompletedOrders());
        assertEquals(5_000L, result.getExpectedCommissionCents());
        assertEquals(5, result.getLinks().size());
    }

    @Test
    void shouldKeepStoreOrderAndCommissionTotalsWhenSwitchingVisitorPeriod() {
        DistPromotionLinkMapper linkMapper = mock(DistPromotionLinkMapper.class);
        DistPromotionEventMapper eventMapper = mock(DistPromotionEventMapper.class);
        DistReferralRecordMapper referralMapper = mock(DistReferralRecordMapper.class);
        DistUserMapper userMapper = mock(DistUserMapper.class);
        DistOrderMapper orderMapper = mock(DistOrderMapper.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        AppStoreDashboardService storeDashboardService = mock(AppStoreDashboardService.class);
        AppPromotionService service = new AppPromotionService(linkMapper, eventMapper, referralMapper, userMapper,
            orderMapper, mock(IDistUserService.class), mock(RedisCache.class),
            mock(OwnerSalesmanAttributionService.class), new com.ruoyi.backend.config.PromotionProperties(), storeService,
            storeDashboardService);

        DistUser manager = new DistUser().setId(100L).setStoreId(1L).setStatus(false)
            .setRoleType(DistUserRoleType.STORE).setPromotionCode("STORE100");
        DistStore store = new DistStore().setId(1L).setStatus("0");
        when(userMapper.selectById(100L)).thenReturn(manager);
        when(storeService.getById(1L)).thenReturn(store);
        when(storeDashboardService.getPromotionTotals(100L))
            .thenReturn(new AppStoreDashboardService.StorePromotionTotals(2L, 5_000L));
        when(linkMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            storeLink(1L, "wechat_scan"), storeLink(2L, "moments"), storeLink(3L, "poster"),
            storeLink(4L, "sea_share"), storeLink(5L, "other")));
        when(eventMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(), List.of(bindEvent(1L, 200L)));
        when(referralMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            new DistReferralRecord().setReferrerId(100L).setBindUserId(200L)
                .setBindTime(LocalDateTime.now().minusDays(90)).setTotalBonusCents(5_000L),
            new DistReferralRecord().setReferrerId(100L).setBindUserId(200L)
                .setBindTime(LocalDateTime.now().minusDays(60)).setTotalBonusCents(2_000L)
                .setStatus("cancelled")));
        when(orderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            new CarOrder().setCustomerUserId(200L).setOrderPaidTime(LocalDateTime.now().minusDays(90)),
            new CarOrder().setCustomerUserId(200L).setDeliveredTime(LocalDateTime.now().minusDays(60))));

        AppPromotionOverviewVO result = service.getStoreOverview(100L, 1);

        assertEquals(2L, result.getCompletedOrders());
        assertEquals(5_000L, result.getExpectedCommissionCents());
        assertEquals(2L, result.getChannels().get(0).getCompletedOrderCount());
        assertEquals(5_000L, result.getChannels().get(0).getExpectedCommissionCents());
    }

    @Test
    void shouldRejectStorePromotionOverviewForNonStoreAccount() {
        DistUserMapper userMapper = mock(DistUserMapper.class);
        when(userMapper.selectById(10L)).thenReturn(new DistUser().setId(10L)
            .setRoleType(DistUserRoleType.SALESMAN).setStatus(false));
        AppPromotionService service = new AppPromotionService(mock(DistPromotionLinkMapper.class),
            mock(DistPromotionEventMapper.class), mock(DistReferralRecordMapper.class), userMapper,
            mock(DistOrderMapper.class), mock(IDistUserService.class), mock(RedisCache.class),
            mock(OwnerSalesmanAttributionService.class), new com.ruoyi.backend.config.PromotionProperties(),
            mock(IDistStoreService.class));

        assertThrows(ServiceException.class, () -> service.getStoreOverview(10L, 1));
    }

    private DistPromotionLink link(Long id, String channel) {
        return new DistPromotionLink()
            .setId(id)
            .setPromoterId(10L)
            .setPromotionCode("SALE10")
            .setChannel(channel)
            .setLinkToken("token-" + id)
            .setStatus(1);
    }

    private DistPromotionLink storeLink(Long id, String channel) {
        return new DistPromotionLink()
            .setId(id)
            .setPromoterId(100L)
            .setPromotionCode("STORE100")
            .setChannel(channel)
            .setLinkToken("store-token-" + id)
            .setStatus(1);
    }

    private DistPromotionEvent bindEvent(Long linkId, Long visitorUserId) {
        return new DistPromotionEvent()
            .setPromotionLinkId(linkId)
            .setEventType("bind")
            .setVisitorUserId(visitorUserId);
    }
}
