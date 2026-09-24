package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
public class DistReportOverviewVO {

    private String filterSummary;

    private String commissionCaliberRemark;

    private String viewType;

    private String viewTitle;

    private List<DistReportMetricVO> summaryMetrics = new ArrayList<>();

    private List<DistReportStoreRowVO> storeRows = new ArrayList<>();

    private Long newCarSalesCount;

    private BigDecimal newCarSalesAmount;

    private Long newCarDeliveredCount;

    private Long registerUserCount;

    private Long deliveredUserCount;

    private Long deliveredOrderCount;

    private Long performanceOrderCount;

    private BigDecimal performanceAmount;

    private Long registerPerformanceOrderCount;
    private BigDecimal registerPerformanceAmount;
    private Long deliveryPerformanceOrderCount;
    private BigDecimal deliveryPerformanceAmount;

    private Long storeTotalCount;

    private Long storeNewCount;

    private Long storeSignedCount;

    private Long storeDisabledCount;

    private Long storeOrderCount;

    private Long storeDeliveredCount;

    private BigDecimal storeSalesAmount;

    private Long storeManagerTotalCount;
    private Long storeManagerNewCount;
    private Long storeManagerActiveCount;
    private Long storeManagerLeftCount;

    private Long financeOrderCount;

    private BigDecimal financeLoanAmount;

    private Long insuranceRecordCount;

    private BigDecimal insurancePremiumAmount;

    private Long licenseAuditCount;

    private Long accessoryOrderCount;

    private Long accessorySalesUnits;

    private BigDecimal accessorySalesAmount;

    private Long chargingOrderCount;

    private BigDecimal chargingRevenue;

    private BigDecimal chargingElectricityKwh;

    private Long afterSaleOrderCount;

    private Long maintenanceOrderCount;

    private Long rescueOrderCount;

    private BigDecimal afterSaleRevenue;

    private Long referralRecordCount;

    private Long referralCompletedCount;

    private BigDecimal referralRewardAmount;

    private BigDecimal commissionExpenseTotal;

    private BigDecimal commissionPendingAmount;

    private BigDecimal commissionSettledAmount;

    private Long equityGrantCount;

    private BigDecimal equityGrantAmount;

    private BigDecimal optionGrantAmount;

    private BigDecimal shareGrantQuantity;

    private List<DistReportSeriesItemVO> orderFlowStats = new ArrayList<>();

    private List<DistReportSeriesItemVO> businessComposition = new ArrayList<>();

    private List<DistReportSeriesItemVO> levelDistribution = new ArrayList<>();

    private List<DistReportTrendVO> trendList = new ArrayList<>();
}
