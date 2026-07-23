package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.enums.CarOwnerType;
import com.ruoyi.backend.mapper.DistReferralTeamTreeMapper;
import com.ruoyi.backend.service.DistReferralIncomeDetailService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.DistUserRoleService;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistUserService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DistReferralRewardServiceImplTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), "referral-reward-test"),
            DistReferralRecord.class);
    }

    @Test
    void shouldReturnOwnerTypeCodeAndAggregateCountsBeyondRecentRecords() {
        IDistUserService userService = mock(IDistUserService.class);
        DistUserRoleService userRoleService = mock(DistUserRoleService.class);
        DistReferralRecordService referralRecordService = spy(new DistReferralRecordService());
        DistReferralIncomeDetailService incomeDetailService = mock(DistReferralIncomeDetailService.class);
        DistReferralTeamTreeMapper teamTreeMapper = mock(DistReferralTeamTreeMapper.class);
        IDeliveryRuleConfigService ruleConfigService = mock(IDeliveryRuleConfigService.class);

        DistReferralRewardServiceImpl service = spy(new DistReferralRewardServiceImpl(
            userService,
            userRoleService,
            referralRecordService,
            incomeDetailService,
            teamTreeMapper,
            ruleConfigService));

        DistUser user = new DistUser()
            .setId(8L)
            .setUsername("测试推广员")
            .setPromotionCode("LC0008");
        DistUserRole userRole = new DistUserRole()
            .setUserId(8L)
            .setOwnerType(CarOwnerType.PURE_PROMOTION);
        DistReferralReward reward = new DistReferralReward()
            .setUserId(8L)
            .setTotalIncomeCents(1_580_000L);
        DistReferralRecord recentRecord = new DistReferralRecord()
            .setId(10001L)
            .setReferrerId(8L)
            .setReferralType("car")
            .setRefereeName("最近客户")
            .setStatus("ordered");

        when(userService.getById(8L)).thenReturn(user);
        when(userRoleService.getById(8L)).thenReturn(userRole);
        // 调用顺序依次是全部记录、已交付购车、已签约门店；三项均为独立聚合查询。
        doReturn(37L, 29L, 4L).when(referralRecordService).count(any(Wrapper.class));
        when(ruleConfigService.getEffectiveOwnerReferralRewardRule()).thenReturn(null);
        doReturn(reward).when(service).getById(8L);

        AppReferralIncomeVO result = service.getIncomeInfo(8L);

        assertEquals(CarOwnerType.PURE_PROMOTION.getCode(), result.getProfileCard().getOwnerType());
        assertEquals(37, result.getReferralRecordCount());
        assertEquals(29, result.getMilestoneProgress().getCurrentCount());
        assertEquals(4, result.getStoreRewardRule().getStoreReferredCount());
        assertEquals(1_580_000L, result.getTotalIncomeCents());
        verify(referralRecordService, times(3)).count(any(Wrapper.class));

        recentRecord.setDeliveryBonusPaid(1);
        recentRecord.setOrderBonusPaid(1);
        recentRecord.setTotalBonusCents(500_000L);
        Page<DistReferralRecord> sourcePage = new Page<>(2, 100, 37);
        sourcePage.setRecords(List.of(recentRecord));
        Page<DistReferralRecord> pendingSourcePage = new Page<>(1, 20, 37);
        pendingSourcePage.setRecords(List.of(recentRecord));
        doAnswer(invocation -> {
            IPage<DistReferralRecord> requestedPage = invocation.getArgument(0);
            Wrapper<DistReferralRecord> query = invocation.getArgument(1);
            String sql = query.getSqlSegment();
            assertTrue(sql.contains("referrer_id"));
            assertTrue(sql.contains("delivery_bonus_paid"));
            assertTrue(sql.contains("store_signed"));
            if (requestedPage.getCurrent() == 2) {
                assertEquals(100, requestedPage.getSize());
                assertTrue(sql.contains("referee_name"));
                return sourcePage;
            }
            assertEquals(1, requestedPage.getCurrent());
            assertEquals(20, requestedPage.getSize());
            assertTrue(sql.contains("NOT IN"));
            assertFalse(sql.contains("referee_name LIKE"));
            return pendingSourcePage;
        }).when(referralRecordService).page(any(IPage.class), any(Wrapper.class));

        IPage<AppReferralIncomeVO.ReferralRecordVO> recordPage = service.listReferralRecords(
            8L, 2, 500, "completed", "最近客户");

        assertEquals(37, recordPage.getTotal());
        assertEquals(1, recordPage.getRecords().size());
        assertEquals("delivered", recordPage.getRecords().get(0).getStatus());
        assertTrue(recordPage.getRecords().get(0).getOrderBonusPaid());
        IPage<AppReferralIncomeVO.ReferralRecordVO> pendingPage = service.listReferralRecords(
            8L, 1, 20, "pending", null);
        assertEquals(37, pendingPage.getTotal());
        assertEquals(1, pendingPage.getCurrent());
        assertThrows(com.ruoyi.common.exception.ServiceException.class,
            () -> service.listReferralRecords(8L, 1, 20, "unknown", null));
    }
}
