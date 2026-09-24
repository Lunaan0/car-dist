package com.ruoyi.server.support;

import com.ruoyi.server.entity.vo.DistReportTrendVO;
import com.ruoyi.server.enums.DistUserLevel;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** 分销报表聚合阶段使用的可变累加器。 */
public final class OverviewAccumulator {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public final QueryContext context;
    public long newCarSalesCount;
    public BigDecimal newCarSalesAmount = BigDecimal.ZERO;
    public long newCarDeliveredCount;
    public long registerUserCount;
    public long deliveredUserCount;
    public long deliveredOrderCount;
    public long performanceOrderCount;
    public BigDecimal performanceAmount = BigDecimal.ZERO;
    public long registerPerformanceOrderCount;
    public BigDecimal registerPerformanceAmount = BigDecimal.ZERO;
    public long deliveryPerformanceOrderCount;
    public BigDecimal deliveryPerformanceAmount = BigDecimal.ZERO;
    public long storeTotalCount;
    public long storeNewCount;
    public long storeSignedCount;
    public long storeDisabledCount;
    public long storeOrderCount;
    public long storeDeliveredCount;
    public BigDecimal storeSalesAmount = BigDecimal.ZERO;
    public long storeManagerTotalCount;
    public long storeManagerNewCount;
    public long storeManagerActiveCount;
    public long storeManagerLeftCount;
    public final Map<Long, com.ruoyi.server.entity.vo.DistReportStoreRowVO> storeRows = new LinkedHashMap<>();
    public final java.util.Set<Long> deliveredUserIds = new java.util.HashSet<>();
    public final Map<String, java.util.Set<Long>> deliveredUserIdsByDate = new LinkedHashMap<>();
    public long financeOrderCount;
    public BigDecimal financeLoanAmount = BigDecimal.ZERO;
    public long insuranceRecordCount;
    public BigDecimal insurancePremiumAmount = BigDecimal.ZERO;
    public long licenseAuditCount;
    public long accessoryOrderCount;
    public long accessorySalesUnits;
    public BigDecimal accessorySalesAmount = BigDecimal.ZERO;
    public long chargingOrderCount;
    public BigDecimal chargingRevenue = BigDecimal.ZERO;
    public BigDecimal chargingElectricityKwh = BigDecimal.ZERO;
    public long afterSaleOrderCount;
    public long maintenanceOrderCount;
    public long rescueOrderCount;
    public BigDecimal afterSaleRevenue = BigDecimal.ZERO;
    public long referralRecordCount;
    public long referralCompletedCount;
    public BigDecimal referralRewardAmount = BigDecimal.ZERO;
    public BigDecimal commissionExpenseTotal = BigDecimal.ZERO;
    public BigDecimal commissionPendingAmount = BigDecimal.ZERO;
    public BigDecimal commissionSettledAmount = BigDecimal.ZERO;
    public long equityGrantCount;
    public BigDecimal equityGrantAmount = BigDecimal.ZERO;
    public BigDecimal optionGrantAmount = BigDecimal.ZERO;
    public BigDecimal shareGrantQuantity = BigDecimal.ZERO;
    public final Map<String, Long> orderFlowCount = new LinkedHashMap<>();
    public final Map<String, BigDecimal> businessAmountMap = new LinkedHashMap<>();
    public final Map<DistUserLevel, Long> levelCount = new EnumMap<>(DistUserLevel.class);
    public final LinkedHashMap<String, DistReportTrendVO> trendMap = new LinkedHashMap<>();

    public OverviewAccumulator(QueryContext context) {
        this.context = context;
        LocalDate current = context.beginDate;
        while (!current.isAfter(context.endDate)) {
            String statDate = current.format(DATE_FORMATTER);
            trendMap.put(statDate, createTrend(statDate));
            current = current.plusDays(1);
        }
    }

    public DistReportTrendVO getTrend(String statDate) {
        return trendMap.computeIfAbsent(statDate, this::createTrend);
    }

    private DistReportTrendVO createTrend(String statDate) {
        DistReportTrendVO trendVO = new DistReportTrendVO();
        trendVO.setStatDate(statDate);
        trendVO.setRegisterUserCount(0L);
        trendVO.setDeliveredUserCount(0L);
        trendVO.setDeliveredOrderCount(0L);
        trendVO.setPerformanceOrderCount(0L);
        trendVO.setPerformanceAmount(BigDecimal.ZERO);
        trendVO.setRegisterPerformanceOrderCount(0L);
        trendVO.setRegisterPerformanceAmount(BigDecimal.ZERO);
        trendVO.setDeliveryPerformanceOrderCount(0L);
        trendVO.setDeliveryPerformanceAmount(BigDecimal.ZERO);
        trendVO.setStoreCreatedCount(0L);
        trendVO.setStoreActiveCount(0L);
        trendVO.setStoreDisabledCount(0L);
        trendVO.setStoreManagerCreatedCount(0L);
        trendVO.setStoreManagerActiveCount(0L);
        trendVO.setStoreManagerLeftCount(0L);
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
