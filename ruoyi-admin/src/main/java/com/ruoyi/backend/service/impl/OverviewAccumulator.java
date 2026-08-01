package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.vo.DistReportTrendVO;
import com.ruoyi.backend.enums.DistUserLevel;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** 分销报表聚合阶段使用的可变累加器。 */
final class OverviewAccumulator {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    final QueryContext context;
    long newCarSalesCount;
    BigDecimal newCarSalesAmount = BigDecimal.ZERO;
    long newCarDeliveredCount;
    long financeOrderCount;
    BigDecimal financeLoanAmount = BigDecimal.ZERO;
    long insuranceRecordCount;
    BigDecimal insurancePremiumAmount = BigDecimal.ZERO;
    long licenseAuditCount;
    long accessoryOrderCount;
    long accessorySalesUnits;
    BigDecimal accessorySalesAmount = BigDecimal.ZERO;
    long chargingOrderCount;
    BigDecimal chargingRevenue = BigDecimal.ZERO;
    BigDecimal chargingElectricityKwh = BigDecimal.ZERO;
    long afterSaleOrderCount;
    long maintenanceOrderCount;
    long rescueOrderCount;
    BigDecimal afterSaleRevenue = BigDecimal.ZERO;
    long referralRecordCount;
    long referralCompletedCount;
    BigDecimal referralRewardAmount = BigDecimal.ZERO;
    BigDecimal commissionExpenseTotal = BigDecimal.ZERO;
    BigDecimal commissionPendingAmount = BigDecimal.ZERO;
    BigDecimal commissionSettledAmount = BigDecimal.ZERO;
    long equityGrantCount;
    BigDecimal equityGrantAmount = BigDecimal.ZERO;
    BigDecimal optionGrantAmount = BigDecimal.ZERO;
    BigDecimal shareGrantQuantity = BigDecimal.ZERO;
    final Map<String, Long> orderFlowCount = new LinkedHashMap<>();
    final Map<String, BigDecimal> businessAmountMap = new LinkedHashMap<>();
    final Map<DistUserLevel, Long> levelCount = new EnumMap<>(DistUserLevel.class);
    final LinkedHashMap<String, DistReportTrendVO> trendMap = new LinkedHashMap<>();

    OverviewAccumulator(QueryContext context) {
        this.context = context;
        LocalDate current = context.beginDate;
        while (!current.isAfter(context.endDate)) {
            String statDate = current.format(DATE_FORMATTER);
            trendMap.put(statDate, createTrend(statDate));
            current = current.plusDays(1);
        }
    }

    DistReportTrendVO getTrend(String statDate) {
        return trendMap.computeIfAbsent(statDate, this::createTrend);
    }

    private DistReportTrendVO createTrend(String statDate) {
        DistReportTrendVO trendVO = new DistReportTrendVO();
        trendVO.setStatDate(statDate);
        trendVO.setNewCarSalesCount(0L);
        trendVO.setNewCarSalesAmount(BigDecimal.ZERO);
        trendVO.setFinanceOrderCount(0L);
        trendVO.setFinanceLoanAmount(BigDecimal.ZERO);
        trendVO.setInsuranceRecordCount(0L);
        trendVO.setInsurancePremiumAmount(BigDecimal.ZERO);
        trendVO.setLicenseAuditCount(0L);
        trendVO.setAccessoryOrderCount(0L);
        trendVO.setAccessorySalesUnits(0L);
        trendVO.setAccessorySalesAmount(BigDecimal.ZERO);
        trendVO.setChargingOrderCount(0L);
        trendVO.setChargingRevenue(BigDecimal.ZERO);
        trendVO.setAfterSaleOrderCount(0L);
        trendVO.setAfterSaleRevenue(BigDecimal.ZERO);
        trendVO.setReferralCount(0L);
        trendVO.setCommissionExpenseAmount(BigDecimal.ZERO);
        trendVO.setEquityGrantCount(0L);
        return trendVO;
    }
}
