package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.SalesmanBusinessDataQueryDTO;
import com.ruoyi.backend.entity.vo.SalesmanBusinessDataVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.SalesmanBusinessDataMapper;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SalesmanBusinessDataServiceTest {

    @Test
    void shouldAggregateFrozenLedgerAmountsInCents() {
        SalesmanBusinessDataMapper mapper = mock(SalesmanBusinessDataMapper.class);
        when(mapper.selectStatistics(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                statistics("new_car", 125_600L, 1L, 1L, 12_560L),
                statistics("accessory", 3_852L, 1L, 1L, 193L),
                statistics("customer_referral", 500L, 1L, 1L, 500L),
                statistics("charging", 8_000L, 1L, 1L, 400L),
                statistics("after_sale", 12_000L, 1L, 1L, 600L)));
        when(mapper.countDistinctCustomers(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any())).thenReturn(1L);

        SalesmanBusinessDataVO result = service(mapper).getBusinessData(9L, query());

        assertEquals(149_452L, result.getTransactionAmountCents());
        assertEquals(4L, result.getTransactionOrderCount());
        assertEquals(1L, result.getTransactionCustomerCount());
        assertEquals(14_253L, result.getCommissionAmountCents());
        assertEquals("new_car", result.getBusinessTypeStatistics().get(0).getBusinessType());
        assertEquals(125_600L, result.getBusinessTypeStatistics().get(0).getTransactionAmountCents());
        assertEquals("accessory", result.getBusinessTypeStatistics().get(1).getBusinessType());
        assertEquals(3_852L, result.getBusinessTypeStatistics().get(1).getTransactionAmountCents());
        assertEquals("customer_referral", result.getBusinessTypeStatistics().get(2).getBusinessType());
        assertEquals(500L, result.getBusinessTypeStatistics().get(2).getCommissionAmountCents());
    }

    @Test
    void shouldReturnEmptyPageWhenOffsetExceedsTotal() {
        SalesmanBusinessDataMapper mapper = mock(SalesmanBusinessDataMapper.class);
        when(mapper.countDetails(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any())).thenReturn(2L);

        SalesmanBusinessDataQueryDTO query = query();
        query.setPageNum(100_000);
        query.setPageSize(1);
        IPage<SalesmanBusinessDataVO.BusinessDetailVO> page = service(mapper)
            .listBusinessDetails(9L, query);

        assertEquals(2L, page.getTotal());
        assertEquals(0, page.getRecords().size());
    }

    @Test
    void shouldRejectNonSalesmanAccount() {
        SalesmanBusinessDataMapper mapper = mock(SalesmanBusinessDataMapper.class);
        IDistUserService userService = mock(IDistUserService.class);
        DistUser user = new DistUser();
        user.setId(9L);
        user.setStoreId(1L);
        user.setRoleType(DistUserRoleType.OWNER);
        user.setStatus(false);
        when(userService.getById(9L)).thenReturn(user);

        assertThrows(ServiceException.class, () -> new SalesmanBusinessDataService(mapper, userService,
            mock(IDistStoreService.class)).getBusinessData(9L, query()));
    }

    @Test
    void shouldRejectDateRangeLongerThanOneYear() {
        SalesmanBusinessDataQueryDTO query = query();
        query.setEndDate(query.getStartDate().plusDays(367));

        assertEquals(false, query.isDateRangeValid());
    }

    @Test
    void shouldDefaultToTodayWhenDateRangeIsOmitted() {
        SalesmanBusinessDataMapper mapper = mock(SalesmanBusinessDataMapper.class);
        when(mapper.selectStatistics(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(mapper.countDistinctCustomers(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any())).thenReturn(0L);

        SalesmanBusinessDataVO result = service(mapper).getBusinessData(9L, new SalesmanBusinessDataQueryDTO());

        assertNotNull(result.getStartDate());
        assertEquals(result.getStartDate(), result.getEndDate());
    }

    private SalesmanBusinessDataQueryDTO query() {
        SalesmanBusinessDataQueryDTO query = new SalesmanBusinessDataQueryDTO();
        query.setStartDate(LocalDate.of(2026, 7, 1));
        query.setEndDate(LocalDate.of(2026, 7, 31));
        return query;
    }

    private SalesmanBusinessDataService service(SalesmanBusinessDataMapper mapper) {
        IDistUserService userService = mock(IDistUserService.class);
        IDistStoreService storeService = mock(IDistStoreService.class);
        DistUser user = new DistUser();
        user.setId(9L);
        user.setStoreId(1L);
        user.setRoleType(DistUserRoleType.SALESMAN);
        user.setStatus(false);
        DistStore store = new DistStore();
        store.setId(1L);
        store.setStatus("0");
        when(userService.getById(9L)).thenReturn(user);
        when(storeService.getById(1L)).thenReturn(store);
        return new SalesmanBusinessDataService(mapper, userService, storeService);
    }

    private SalesmanBusinessDataVO.BusinessTypeStatisticsVO statistics(String type, Long amount, Long orderCount,
                                                                          Long customerCount, Long commissionAmount) {
        return SalesmanBusinessDataVO.BusinessTypeStatisticsVO.builder().businessType(type)
            .transactionAmountCents(amount).transactionOrderCount(orderCount).transactionCustomerCount(customerCount)
            .commissionAmountCents(commissionAmount).build();
    }
}
