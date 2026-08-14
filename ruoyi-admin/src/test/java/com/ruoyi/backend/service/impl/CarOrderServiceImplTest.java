package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.backend.entity.vo.AppRepaymentOverviewVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

class CarOrderServiceImplTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "app-current-repayment-order"), CarOrder.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "app-current-repayment-info"), CarOrderInfo.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "app-current-repayment-finance"), CarFinanceCase.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "app-current-repayment-record"), CarOrderRepaymentRecord.class);
    }

    @Test
    void shouldSelectLatestCompletedLoanNewCarOrder() {
        CarOrderInfoMapper infoMapper = mock(CarOrderInfoMapper.class);
        CarFinanceCaseMapper financeCaseMapper = mock(CarFinanceCaseMapper.class);
        CarOrderRepaymentRecordMapper repaymentMapper = mock(CarOrderRepaymentRecordMapper.class);
        CarOrderServiceImpl service = spy(new CarOrderServiceImpl(infoMapper, financeCaseMapper, repaymentMapper,
            mock(CarOrderFlowLogMapper.class), mock(CarVariantMapper.class), mock(CarModelMapper.class),
            mock(com.ruoyi.backend.mapper.DistLoanSettlementCaseMapper.class),
            mock(com.ruoyi.backend.service.IDistUserReminderSettingService.class),
            mock(com.ruoyi.system.service.ISysConfigService.class),
            mock(com.ruoyi.backend.service.RepaymentReminderPolicy.class)));
        CarOrder order = new CarOrder().setId(301L).setUserId(42L).setOrderType("new_car")
            .setPaymentType(PaymentType.LOAN).setOrderStatus(CarOrderStatus.COMPLETED);
        CarOrderInfo info = new CarOrderInfo().setOrderId(301L).setLoanYears(2)
            .setLoanAmountCents(1_000_000L).setMonthlyPaymentCents(50_000L);
        CarFinanceCase financeCase = new CarFinanceCase();
        financeCase.setOrderId(301L);
        financeCase.setInstitutionName("测试银行");
        financeCase.setFundedAmountCents(15_184_000L);
        financeCase.setMonthlyPaymentCents(328_000L);
        financeCase.setTotalPeriods(36);
        financeCase.setStatus("repaying");
        doReturn(List.of(order)).when(service).list(any(Wrapper.class));
        when(infoMapper.selectOne(any())).thenReturn(info);
        when(financeCaseMapper.selectOne(any())).thenReturn(financeCase);
        when(repaymentMapper.selectList(any())).thenReturn(List.of(
            new CarOrderRepaymentRecord().setOrderId(301L).setPeriodNo(1)
                .setDueDate(LocalDate.of(2026, 4, 28)).setDueAmountCents(328_000L)
                .setDiscountCents(328_000L).setStatus("paid"),
            new CarOrderRepaymentRecord().setOrderId(301L).setPeriodNo(2)
                .setDueDate(LocalDate.of(2026, 5, 28)).setDueAmountCents(328_000L)
                .setDiscountCents(328_000L).setStatus("paid"),
            new CarOrderRepaymentRecord().setOrderId(301L).setPeriodNo(3)
                .setDueDate(LocalDate.of(2026, 6, 28)).setDueAmountCents(328_000L)
                .setDiscountCents(328_000L).setStatus("paid"),
            new CarOrderRepaymentRecord().setOrderId(301L).setPeriodNo(4)
                .setDueDate(LocalDate.of(2026, 7, 28)).setDueAmountCents(328_000L)
                .setStatus("paid"),
            new CarOrderRepaymentRecord().setOrderId(301L).setPeriodNo(5)
                .setDueDate(LocalDate.of(2026, 8, 28)).setDueAmountCents(328_000L)
                .setStatus("unpaid")
        ));

        AppOrderRepaymentDetailVO result = service.getCurrentRepaymentDetail(42L);

        assertEquals(301L, result.getOrderId());
        assertEquals(36, result.getTotalPeriods());
        assertEquals(15_184_000L, result.getLoanAmountCents());
        assertEquals(328_000L, result.getMonthlyPaymentCents());
        assertEquals("测试银行", result.getRepaymentBank());
        assertEquals(4, result.getPaidPeriods());
        assertEquals(32, result.getRemainingPeriods());
        assertEquals(13_872_000L, result.getRemainingPrincipalCents());
        assertEquals(984_000L, result.getDiscountSummary().getTotalDiscountCents());
        assertEquals(3, result.getDiscountSummary().getDiscountedPeriods());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<CarOrder>> queryCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(service).list(queryCaptor.capture());
        LambdaQueryWrapper<CarOrder> query = (LambdaQueryWrapper<CarOrder>) queryCaptor.getValue();
        String sql = query.getSqlSegment().toLowerCase();
        assertTrue(sql.contains("order_type"));
        assertTrue(sql.contains("payment_type"));
        assertTrue(sql.contains("order_status"));
        assertTrue(sql.contains("order by id desc"));
        assertTrue(query.getParamNameValuePairs().containsValue("new_car"));
        assertTrue(query.getParamNameValuePairs().containsValue(PaymentType.LOAN));
        assertTrue(query.getParamNameValuePairs().containsValue(CarOrderStatus.CANCELED));
    }

    @Test
    void shouldNotFallbackToOlderLoanOrderWhenLatestCompletedLoanInfoIsMissing() {
        CarOrderInfoMapper infoMapper = mock(CarOrderInfoMapper.class);
        CarFinanceCaseMapper financeCaseMapper = mock(CarFinanceCaseMapper.class);
        CarOrderRepaymentRecordMapper repaymentMapper = mock(CarOrderRepaymentRecordMapper.class);
        CarOrderServiceImpl service = spy(new CarOrderServiceImpl(infoMapper, financeCaseMapper, repaymentMapper,
            mock(CarOrderFlowLogMapper.class), mock(CarVariantMapper.class), mock(CarModelMapper.class),
            mock(com.ruoyi.backend.mapper.DistLoanSettlementCaseMapper.class),
            mock(com.ruoyi.backend.service.IDistUserReminderSettingService.class),
            mock(com.ruoyi.system.service.ISysConfigService.class),
            mock(com.ruoyi.backend.service.RepaymentReminderPolicy.class)));
        CarOrder latestOrder = new CarOrder().setId(302L).setUserId(42L).setOrderType("new_car")
            .setPaymentType(PaymentType.LOAN).setOrderStatus(CarOrderStatus.COMPLETED);
        doReturn(List.of(latestOrder)).when(service).list(any(Wrapper.class));
        when(infoMapper.selectOne(any())).thenReturn(null);

        assertThrows(ServiceException.class, () -> service.getCurrentRepaymentDetail(42L));
    }

    @Test
    void shouldSelectNearestDueLoanWhenOwnerHasMultipleActiveLoans() {
        CarOrderInfoMapper infoMapper = mock(CarOrderInfoMapper.class);
        CarFinanceCaseMapper financeCaseMapper = mock(CarFinanceCaseMapper.class);
        CarOrderRepaymentRecordMapper repaymentMapper = mock(CarOrderRepaymentRecordMapper.class);
        CarOrderServiceImpl service = spy(new CarOrderServiceImpl(infoMapper, financeCaseMapper, repaymentMapper,
            mock(CarOrderFlowLogMapper.class), mock(CarVariantMapper.class), mock(CarModelMapper.class),
            mock(com.ruoyi.backend.mapper.DistLoanSettlementCaseMapper.class),
            mock(com.ruoyi.backend.service.IDistUserReminderSettingService.class),
            mock(com.ruoyi.system.service.ISysConfigService.class),
            mock(com.ruoyi.backend.service.RepaymentReminderPolicy.class)));
        CarOrder laterLoan = new CarOrder().setId(401L).setUserId(42L).setOrderType("new_car")
            .setPaymentType(PaymentType.LOAN).setOrderStatus(CarOrderStatus.COMPLETED);
        CarOrder nearerLoan = new CarOrder().setId(402L).setUserId(42L).setOrderType("new_car")
            .setPaymentType(PaymentType.LOAN).setOrderStatus(CarOrderStatus.COMPLETED);
        CarOrderInfo laterInfo = new CarOrderInfo().setOrderId(401L).setLoanYears(1)
            .setLoanAmountCents(1_200_000L).setMonthlyPaymentCents(100_000L);
        CarOrderInfo nearerInfo = new CarOrderInfo().setOrderId(402L).setLoanYears(1)
            .setLoanAmountCents(2_400_000L).setMonthlyPaymentCents(200_000L);
        CarFinanceCase laterCase = activeFinanceCase(401L, 100_000L);
        CarFinanceCase nearerCase = activeFinanceCase(402L, 200_000L);
        LocalDate today = LocalDate.now();
        CarOrderRepaymentRecord laterRepayment = new CarOrderRepaymentRecord().setOrderId(401L).setPeriodNo(1)
            .setDueDate(today.plusDays(10)).setDueAmountCents(100_000L).setStatus("unpaid");
        CarOrderRepaymentRecord nearerRepayment = new CarOrderRepaymentRecord().setOrderId(402L).setPeriodNo(1)
            .setDueDate(today.plusDays(2)).setDueAmountCents(200_000L).setStatus("unpaid");

        doReturn(List.of(laterLoan, nearerLoan)).when(service).list(any(Wrapper.class));
        when(infoMapper.selectOne(any())).thenReturn(laterInfo, nearerInfo);
        when(financeCaseMapper.selectOne(any())).thenReturn(laterCase, nearerCase);
        when(repaymentMapper.selectList(any())).thenReturn(List.of(laterRepayment), List.of(nearerRepayment));

        AppRepaymentOverviewVO overview = service.getRepaymentOverview(42L);

        assertEquals(2, overview.getActiveLoanCount());
        assertEquals(402L, overview.getNearestDueLoan().getOrderId());
        assertEquals(List.of(402L, 401L), overview.getLoans().stream()
            .map(AppOrderRepaymentDetailVO::getOrderId).toList());
    }

    private CarFinanceCase activeFinanceCase(Long orderId, Long monthlyPaymentCents) {
        CarFinanceCase financeCase = new CarFinanceCase();
        financeCase.setOrderId(orderId);
        financeCase.setFundedAmountCents(monthlyPaymentCents * 12L);
        financeCase.setMonthlyPaymentCents(monthlyPaymentCents);
        financeCase.setTotalPeriods(12);
        financeCase.setStatus("repaying");
        return financeCase;
    }
}
