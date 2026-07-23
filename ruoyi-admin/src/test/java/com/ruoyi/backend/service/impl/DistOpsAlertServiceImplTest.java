package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import com.ruoyi.backend.entity.domain.DistOpsWarningRecord;
import com.ruoyi.backend.entity.vo.DistOpsTraceVO;
import com.ruoyi.backend.entity.vo.DistOpsWarningSummaryVO;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.DistMessageNotifyLogMapper;
import com.ruoyi.backend.mapper.DistOpsWarningRecordMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistReferralIncomeDetailMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.mapper.DistUserRoleMapper;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.system.mapper.SysOperLogMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DistOpsAlertServiceImplTest {

    @Mock private DistOpsWarningRecordMapper warningRecordMapper;
    @Mock private DistMessageNotifyLogMapper messageNotifyLogMapper;
    @Mock private DistOrderMapper orderMapper;
    @Mock private CarOrderInfoMapper orderInfoMapper;
    @Mock private CarOrderRepaymentRecordMapper repaymentRecordMapper;
    @Mock private CarOrderFlowLogMapper orderFlowLogMapper;
    @Mock private DistReferralRecordMapper referralRecordMapper;
    @Mock private DistReferralIncomeDetailMapper referralIncomeDetailMapper;
    @Mock private DistUserMapper userMapper;
    @Mock private DistStoreMapper storeMapper;
    @Mock private DistUserRoleMapper userRoleMapper;
    @Mock private SysOperLogMapper sysOperLogMapper;
    @Mock private DistAccessScopeService accessScopeService;

    private DistOpsAlertServiceImpl service;

    @BeforeEach
    void setUp() {
        service = spy(new DistOpsAlertServiceImpl(
            warningRecordMapper,
            messageNotifyLogMapper,
            orderMapper,
            orderInfoMapper,
            repaymentRecordMapper,
            orderFlowLogMapper,
            referralRecordMapper,
            referralIncomeDetailMapper,
            userMapper,
            storeMapper,
            userRoleMapper,
            sysOperLogMapper,
            accessScopeService
        ));
        when(warningRecordMapper.selectList(any(Wrapper.class))).thenReturn(Collections.<DistOpsWarningRecord>emptyList());
        when(orderFlowLogMapper.selectList(any(Wrapper.class))).thenReturn(Collections.<CarOrderFlowLog>emptyList());
    }

    @Test
    void shouldHideSystemOperationLogsFromScopedAccounts() {
        when(accessScopeService.hasFullAccess()).thenReturn(false);
        when(accessScopeService.resolveScopedUserIds(true)).thenReturn(List.of(7L));
        when(warningRecordMapper.selectPage(any(Page.class), any(Wrapper.class))).thenReturn(new Page<DistOpsWarningRecord>());

        DistOpsWarningSummaryVO summary = service.getWarningSummary();
        service.listWarningPage(null);
        List<DistOpsTraceVO> traces = service.listTracePage(null).getRecords();

        assertEquals(0L, summary.getOperationTraceCount());
        assertEquals(Collections.emptyList(), traces);
        verify(sysOperLogMapper, never()).countOperLogList();
        verify(sysOperLogMapper, never()).selectOperLogList(any());
        verify(service, never()).refreshWarnings();
    }

    @Test
    void shouldUseDatabaseCountForHeadquartersOperationSummary() {
        when(accessScopeService.hasFullAccess()).thenReturn(true);
        when(sysOperLogMapper.countOperLogList()).thenReturn(31L);

        DistOpsWarningSummaryVO summary = service.getWarningSummary();

        assertEquals(31L, summary.getOperationTraceCount());
        verify(sysOperLogMapper).countOperLogList();
        verify(sysOperLogMapper, never()).selectOperLogList(any());
    }
}
