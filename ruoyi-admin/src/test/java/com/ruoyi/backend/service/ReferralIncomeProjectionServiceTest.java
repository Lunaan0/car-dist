package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.mapper.DistReferralRewardMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 门店合同奖励的投影刷新必须使用门店聚合，不能误用合同记录 ID。 */
class ReferralIncomeProjectionServiceTest {

    @Test
    void refreshRequestRebuildsRecipientsByStoreId() {
        DistReferralIncomeDetailService incomeDetailService = mock(DistReferralIncomeDetailService.class);
        DistReferralRecordService referralRecordService = mock(DistReferralRecordService.class);
        ReferralIncomeProjectionService service = spy(new ReferralIncomeProjectionService(incomeDetailService,
            referralRecordService, mock(DistReferralRewardMapper.class)));
        DistReferralIncomeDetail income = new DistReferralIncomeDetail();
        income.setUserId(11L);
        DistReferralRecord record = new DistReferralRecord();
        record.setReferrerId(22L);
        when(incomeDetailService.list(org.mockito.ArgumentMatchers.<Wrapper<DistReferralIncomeDetail>>any()))
            .thenReturn(List.of(income));
        when(referralRecordService.list(org.mockito.ArgumentMatchers.<Wrapper<DistReferralRecord>>any()))
            .thenReturn(List.of(record));
        doNothing().when(service).rebuildUser(any());
        BusinessOutbox refresh = new BusinessOutbox();
        refresh.setEventType("INCOME_PROJECTION_REFRESH_REQUESTED");
        refresh.setAggregateType("store");
        refresh.setAggregateId(42L);

        service.rebuildAffected(refresh);

        verify(service).rebuildUser(11L);
        verify(service).rebuildUser(22L);
        verify(incomeDetailService).list(org.mockito.ArgumentMatchers.<Wrapper<DistReferralIncomeDetail>>any());
        verify(referralRecordService).list(org.mockito.ArgumentMatchers.<Wrapper<DistReferralRecord>>any());
    }
}
