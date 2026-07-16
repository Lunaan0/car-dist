package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistReportQueryDTO;
import com.ruoyi.backend.entity.vo.DistReportExportVO;
import com.ruoyi.backend.entity.vo.DistReportOverviewVO;
import com.ruoyi.backend.entity.vo.DistReportSeriesItemVO;
import com.ruoyi.backend.entity.vo.DistReportTrendVO;
import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.PayStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.enums.SettlementStatus;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.service.ICarOrderInfoService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.IDistAccessoryOrderItemService;
import com.ruoyi.backend.service.IDistAccessoryOrderService;
import com.ruoyi.backend.service.IDistChargingOrderService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.backend.service.IDistEquityGrantService;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistReferralIncomeDetailService;
import com.ruoyi.backend.service.IDistReferralRecordService;
import com.ruoyi.backend.service.IDistReportCenterService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 分销运营报表的跨业务域聚合实现。
 *
 * <p>各业务域先归集到统一累加器，再一次性生成总览、趋势和构成数据，避免同一指标在不同图表中
 * 使用不同筛选口径。新增业务指标应接入累加器，不能在单一展示模块中单独查询。</p>
 */
@Service
@RequiredArgsConstructor
public class DistReportCenterServiceImpl implements IDistReportCenterService {

    private static final String BUSINESS_NEW_CAR = "new_car";
    private static final String BUSINESS_INSURANCE = "insurance";
    private static final String BUSINESS_ACCESSORY = "accessory";
    private static final String BUSINESS_CHARGING = "charging";
    private static final String BUSINESS_AFTER_SALE = "after_sale";
    private static final String BUSINESS_REFERRAL = "referral";
    private static final String BUSINESS_COMMISSION = "commission";
    private static final String BUSINESS_EQUITY = "equity";

    private static final List<String> ALL_BUSINESS_TYPES = List.of(
        BUSINESS_NEW_CAR,
        BUSINESS_INSURANCE,
        BUSINESS_ACCESSORY,
        BUSINESS_CHARGING,
        BUSINESS_AFTER_SALE,
        BUSINESS_REFERRAL,
        BUSINESS_COMMISSION,
        BUSINESS_EQUITY
    );

    private static final String REFERRAL_STATUS_COMPLETED = "completed";
    private static final String REFERRAL_STATUS_CANCELLED = "cancelled";
    private static final String REFERRAL_SETTLE_PENDING = "pending";
    private static final String REFERRAL_SETTLE_AVAILABLE = "available";
    private static final String REFERRAL_SETTLE_SETTLED = "settled";

    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("0.00");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String COMMISSION_REMARK = "当前佣金口径 = 转介绍收益流水 + 车辆交付服务费；其余业务统一分佣流水待接入后可继续扩展。";

    private final DistAccessScopeService distAccessScopeService;
    private final ICarOrderService carOrderService;
    private final ICarOrderInfoService carOrderInfoService;
    private final IDistAccessoryOrderService distAccessoryOrderService;
    private final IDistAccessoryOrderItemService distAccessoryOrderItemService;
    private final IDistChargingOrderService distChargingOrderService;
    private final IDistChargingStationService distChargingStationService;
    private final IDistMaintenanceOrderService distMaintenanceOrderService;
    private final IDistRescueOrderService distRescueOrderService;
    private final IDistReferralRecordService distReferralRecordService;
    private final IDistReferralIncomeDetailService distReferralIncomeDetailService;
    private final IDistEquityGrantService distEquityGrantService;
    private final IDistUserService distUserService;
    private final CarInsurancePolicyMapper insurancePolicyMapper;

    /**
     * 通过一个统一累加器串行汇总各业务域数据，确保总览卡片、趋势图、构成图使用同一套口径。
     */
    @Override
    public DistReportOverviewVO getOverview(DistReportQueryDTO queryDTO) {
        QueryContext context = buildContext(queryDTO);
        DistReportOverviewVO overview = initOverview(context);
        if (context.noDataScope()) {
            return overview;
        }

        OverviewAccumulator accumulator = new OverviewAccumulator(context);
        processCarOrders(context, accumulator);
        processInsurancePolicies(context, accumulator);
        processAccessoryOrders(context, accumulator);
        processChargingOrders(context, accumulator);
        processAfterSaleOrders(context, accumulator);
        processReferralData(context, accumulator);
        processEquityData(context, accumulator);
        finalizeOverview(overview, accumulator);
        return overview;
    }

    /**
     * 导出数据直接复用总览聚合结果，避免页面展示口径和导出口径逐渐偏离。
     */
    @Override
    public List<DistReportExportVO> listExportData(DistReportQueryDTO queryDTO) {
        DistReportOverviewVO overview = getOverview(queryDTO);
        List<DistReportExportVO> exportList = new ArrayList<>();
        for (DistReportTrendVO trendVO : overview.getTrendList()) {
            DistReportExportVO row = new DistReportExportVO();
            row.setFilterSummary(overview.getFilterSummary());
            row.setStatDate(trendVO.getStatDate());
            row.setNewCarSalesCount(trendVO.getNewCarSalesCount());
            row.setNewCarSalesAmount(trendVO.getNewCarSalesAmount());
            row.setFinanceOrderCount(trendVO.getFinanceOrderCount());
            row.setFinanceLoanAmount(trendVO.getFinanceLoanAmount());
            row.setInsuranceRecordCount(trendVO.getInsuranceRecordCount());
            row.setInsurancePremiumAmount(trendVO.getInsurancePremiumAmount());
            row.setLicenseAuditCount(trendVO.getLicenseAuditCount());
            row.setAccessoryOrderCount(trendVO.getAccessoryOrderCount());
            row.setAccessorySalesUnits(trendVO.getAccessorySalesUnits());
            row.setAccessorySalesAmount(trendVO.getAccessorySalesAmount());
            row.setChargingOrderCount(trendVO.getChargingOrderCount());
            row.setChargingRevenue(trendVO.getChargingRevenue());
            row.setAfterSaleOrderCount(trendVO.getAfterSaleOrderCount());
            row.setAfterSaleRevenue(trendVO.getAfterSaleRevenue());
            row.setReferralRecordCount(trendVO.getReferralCount());
            row.setCommissionExpenseTotal(trendVO.getCommissionExpenseAmount());
            row.setEquityGrantCount(trendVO.getEquityGrantCount());
            exportList.add(row);
        }

        DistReportExportVO summaryRow = new DistReportExportVO();
        summaryRow.setFilterSummary(overview.getFilterSummary() + " / 汇总");
        summaryRow.setStatDate("汇总");
        summaryRow.setNewCarSalesCount(overview.getNewCarSalesCount());
        summaryRow.setNewCarSalesAmount(overview.getNewCarSalesAmount());
        summaryRow.setFinanceOrderCount(overview.getFinanceOrderCount());
        summaryRow.setFinanceLoanAmount(overview.getFinanceLoanAmount());
        summaryRow.setInsuranceRecordCount(overview.getInsuranceRecordCount());
        summaryRow.setInsurancePremiumAmount(overview.getInsurancePremiumAmount());
        summaryRow.setLicenseAuditCount(overview.getLicenseAuditCount());
        summaryRow.setAccessoryOrderCount(overview.getAccessoryOrderCount());
        summaryRow.setAccessorySalesUnits(overview.getAccessorySalesUnits());
        summaryRow.setAccessorySalesAmount(overview.getAccessorySalesAmount());
        summaryRow.setChargingOrderCount(overview.getChargingOrderCount());
        summaryRow.setChargingRevenue(overview.getChargingRevenue());
        summaryRow.setChargingElectricityKwh(overview.getChargingElectricityKwh());
        summaryRow.setAfterSaleOrderCount(overview.getAfterSaleOrderCount());
        summaryRow.setAfterSaleRevenue(overview.getAfterSaleRevenue());
        summaryRow.setReferralRecordCount(overview.getReferralRecordCount());
        summaryRow.setReferralCompletedCount(overview.getReferralCompletedCount());
        summaryRow.setReferralRewardAmount(overview.getReferralRewardAmount());
        summaryRow.setCommissionExpenseTotal(overview.getCommissionExpenseTotal());
        summaryRow.setCommissionPendingAmount(overview.getCommissionPendingAmount());
        summaryRow.setCommissionSettledAmount(overview.getCommissionSettledAmount());
        summaryRow.setEquityGrantCount(overview.getEquityGrantCount());
        summaryRow.setEquityGrantAmount(overview.getEquityGrantAmount());
        summaryRow.setOptionGrantAmount(overview.getOptionGrantAmount());
        summaryRow.setShareGrantQuantity(overview.getShareGrantQuantity());
        exportList.add(summaryRow);
        return exportList;
    }

    /**
     * 先初始化一个全量字段都带默认值的总览对象，后续累计时就不需要反复判空。
     */
    private DistReportOverviewVO initOverview(QueryContext context) {
        DistReportOverviewVO overview = new DistReportOverviewVO();
        overview.setFilterSummary(context.filterSummary());
        overview.setCommissionCaliberRemark(COMMISSION_REMARK);
        overview.setNewCarSalesCount(0L);
        overview.setNewCarSalesAmount(BigDecimal.ZERO);
        overview.setNewCarDeliveredCount(0L);
        overview.setFinanceOrderCount(0L);
        overview.setFinanceLoanAmount(BigDecimal.ZERO);
        overview.setInsuranceRecordCount(0L);
        overview.setInsurancePremiumAmount(BigDecimal.ZERO);
        overview.setLicenseAuditCount(0L);
        overview.setAccessoryOrderCount(0L);
        overview.setAccessorySalesUnits(0L);
        overview.setAccessorySalesAmount(BigDecimal.ZERO);
        overview.setChargingOrderCount(0L);
        overview.setChargingRevenue(BigDecimal.ZERO);
        overview.setChargingElectricityKwh(BigDecimal.ZERO);
        overview.setAfterSaleOrderCount(0L);
        overview.setMaintenanceOrderCount(0L);
        overview.setRescueOrderCount(0L);
        overview.setAfterSaleRevenue(BigDecimal.ZERO);
        overview.setReferralRecordCount(0L);
        overview.setReferralCompletedCount(0L);
        overview.setReferralRewardAmount(BigDecimal.ZERO);
        overview.setCommissionExpenseTotal(BigDecimal.ZERO);
        overview.setCommissionPendingAmount(BigDecimal.ZERO);
        overview.setCommissionSettledAmount(BigDecimal.ZERO);
        overview.setEquityGrantCount(0L);
        overview.setEquityGrantAmount(BigDecimal.ZERO);
        overview.setOptionGrantAmount(BigDecimal.ZERO);
        overview.setShareGrantQuantity(BigDecimal.ZERO);
        return overview;
    }

    /**
     * 当所有业务域都汇总完成后，再统一把累加器结果写回响应对象并生成图表数据。
     */
    private void finalizeOverview(DistReportOverviewVO overview, OverviewAccumulator accumulator) {
        overview.setNewCarSalesCount(accumulator.newCarSalesCount);
        overview.setNewCarSalesAmount(scale(accumulator.newCarSalesAmount));
        overview.setNewCarDeliveredCount(accumulator.newCarDeliveredCount);
        overview.setFinanceOrderCount(accumulator.financeOrderCount);
        overview.setFinanceLoanAmount(scale(accumulator.financeLoanAmount));
        overview.setInsuranceRecordCount(accumulator.insuranceRecordCount);
        overview.setInsurancePremiumAmount(scale(accumulator.insurancePremiumAmount));
        overview.setLicenseAuditCount(accumulator.licenseAuditCount);
        overview.setAccessoryOrderCount(accumulator.accessoryOrderCount);
        overview.setAccessorySalesUnits(accumulator.accessorySalesUnits);
        overview.setAccessorySalesAmount(scale(accumulator.accessorySalesAmount));
        overview.setChargingOrderCount(accumulator.chargingOrderCount);
        overview.setChargingRevenue(scale(accumulator.chargingRevenue));
        overview.setChargingElectricityKwh(scale(accumulator.chargingElectricityKwh));
        overview.setAfterSaleOrderCount(accumulator.afterSaleOrderCount);
        overview.setMaintenanceOrderCount(accumulator.maintenanceOrderCount);
        overview.setRescueOrderCount(accumulator.rescueOrderCount);
        overview.setAfterSaleRevenue(scale(accumulator.afterSaleRevenue));
        overview.setReferralRecordCount(accumulator.referralRecordCount);
        overview.setReferralCompletedCount(accumulator.referralCompletedCount);
        overview.setReferralRewardAmount(scale(accumulator.referralRewardAmount));
        overview.setCommissionExpenseTotal(scale(accumulator.commissionExpenseTotal));
        overview.setCommissionPendingAmount(scale(accumulator.commissionPendingAmount));
        overview.setCommissionSettledAmount(scale(accumulator.commissionSettledAmount));
        overview.setEquityGrantCount(accumulator.equityGrantCount);
        overview.setEquityGrantAmount(scale(accumulator.equityGrantAmount));
        overview.setOptionGrantAmount(scale(accumulator.optionGrantAmount));
        overview.setShareGrantQuantity(scale(accumulator.shareGrantQuantity, 4));
        overview.setOrderFlowStats(buildOrderFlowStats(accumulator));
        overview.setBusinessComposition(buildBusinessComposition(accumulator));
        overview.setLevelDistribution(buildLevelDistribution(accumulator));
        overview.setTrendList(new ArrayList<>(accumulator.trendMap.values()));
    }

    /**
     * 新车销售和服务费佣金都来自订单域，因此这里一次扫描订单表，分别沉淀到不同统计口径。
     */
    private void processCarOrders(QueryContext context, OverviewAccumulator accumulator) {
        if (!context.includes(BUSINESS_NEW_CAR) && !context.includes(BUSINESS_COMMISSION)) {
            return;
        }
        List<CarOrder> orders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getId, CarOrder::getUserId, CarOrder::getStoreId, CarOrder::getOrderStatus,
                CarOrder::getPaymentType, CarOrder::getDeliveredTime, CarOrder::getTotalAmount,
                CarOrder::getServiceFee, CarOrder::getServiceFeeStatus, CarOrder::getCreateTime)
            .ge(CarOrder::getCreateTime, context.beginTime)
            .lt(CarOrder::getCreateTime, context.endTimeExclusive));
        if (orders.isEmpty()) {
            return;
        }

        Set<Long> orderIds = orders.stream().map(CarOrder::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> userIds = orders.stream().map(CarOrder::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CarOrderInfo> infoMap = loadCarOrderInfoMap(orderIds);
        Map<Long, DistUser> userMap = loadUserMap(userIds);

        for (CarOrder order : orders) {
            // 先做权限和筛选拦截，不在当前查询范围内的订单直接跳过。
            DistUser user = resolveMatchedUser(context, order.getUserId(), userMap);
            if (user == null) {
                continue;
            }

            if (context.includes(BUSINESS_NEW_CAR)) {
                // 新车统计既要更新总览累计值，也要同步更新对应日期的趋势值。
                accumulator.orderFlowCount.merge(resolveCarOrderFlowName(order.getOrderStatus()), 1L, Long::sum);
                addLevelRecord(accumulator, user);
                CarOrderInfo info = infoMap.get(order.getId());
                DistReportTrendVO trend = resolveTrend(accumulator, order.getCreateTime());
                if (isDelivered(order)) {
                    BigDecimal salesAmount = centsToYuan(order.getTotalAmount());
                    accumulator.newCarSalesCount++;
                    accumulator.newCarSalesAmount = accumulator.newCarSalesAmount.add(salesAmount);
                    mergeBusinessAmount(accumulator, BUSINESS_NEW_CAR, salesAmount);
                    trend.setNewCarSalesCount(trend.getNewCarSalesCount() + 1);
                    trend.setNewCarSalesAmount(trend.getNewCarSalesAmount().add(salesAmount));
                }
                if (order.getDeliveredTime() != null) {
                    accumulator.newCarDeliveredCount++;
                }
                if (PaymentType.LOAN.equals(order.getPaymentType()) && info != null) {
                    accumulator.financeOrderCount++;
                    BigDecimal loanAmount = centsToYuan(info.getLoanAmountCents());
                    accumulator.financeLoanAmount = accumulator.financeLoanAmount.add(loanAmount);
                    trend.setFinanceOrderCount(trend.getFinanceOrderCount() + 1);
                    trend.setFinanceLoanAmount(trend.getFinanceLoanAmount().add(loanAmount));
                }
                if (info != null && info.getCurrentStep() != null
                    && info.getCurrentStep().getCode() >= CarOrderCurrentStep.LICENSE_AUDIT.getCode()) {
                    accumulator.licenseAuditCount++;
                    trend.setLicenseAuditCount(trend.getLicenseAuditCount() + 1);
                }
            }

            if (context.includes(BUSINESS_COMMISSION) && order.getServiceFee() != null && order.getServiceFee() > 0) {
                // 服务费按已结算/待结算拆分，供佣金支出卡片直接展示。
                BigDecimal serviceFee = centsToYuan(order.getServiceFee());
                accumulator.commissionExpenseTotal = accumulator.commissionExpenseTotal.add(serviceFee);
                if (SettlementStatus.SETTLED.equals(order.getServiceFeeStatus())) {
                    accumulator.commissionSettledAmount = accumulator.commissionSettledAmount.add(serviceFee);
                } else {
                    accumulator.commissionPendingAmount = accumulator.commissionPendingAmount.add(serviceFee);
                }
                recordCommissionExpense(accumulator, order.getCreateTime(), serviceFee);
            }
        }
    }

    /**
     * 保险业绩以已生效保单为准，按保单生效日归属统计周期；不再依据订单上的到期提醒字段推断成交。
     * 保费计入保险业务成交额，保单佣金计入统一分佣支出，二者均需先通过订单归属的权限过滤。
     */
    private void processInsurancePolicies(QueryContext context, OverviewAccumulator accumulator) {
        if (!context.includes(BUSINESS_INSURANCE) && !context.includes(BUSINESS_COMMISSION)) {
            return;
        }
        List<CarInsurancePolicy> policies = insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getStatus, "effective")
            .ge(CarInsurancePolicy::getEffectiveDate, context.beginDate)
            .le(CarInsurancePolicy::getEffectiveDate, context.endDate));
        if (policies.isEmpty()) return;
        Set<Long> orderIds = policies.stream().map(CarInsurancePolicy::getOrderId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CarOrder> orderMap = carOrderService.listByIds(orderIds).stream().collect(Collectors.toMap(CarOrder::getId, item -> item));
        Set<Long> userIds = orderMap.values().stream().map(CarOrder::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, DistUser> userMap = loadUserMap(userIds);
        for (CarInsurancePolicy policy : policies) {
            CarOrder order = orderMap.get(policy.getOrderId());
            if (order == null || resolveMatchedUser(context, order.getUserId(), userMap) == null) continue;
            DistReportTrendVO trend = accumulator.getTrend(policy.getEffectiveDate().format(DATE_FORMATTER));
            BigDecimal premium = centsToYuan(policy.getPremiumCents());
            if (context.includes(BUSINESS_INSURANCE)) {
                accumulator.insuranceRecordCount++;
                accumulator.insurancePremiumAmount = accumulator.insurancePremiumAmount.add(premium);
                mergeBusinessAmount(accumulator, BUSINESS_INSURANCE, premium);
                trend.setInsuranceRecordCount(trend.getInsuranceRecordCount() + 1);
                trend.setInsurancePremiumAmount(trend.getInsurancePremiumAmount().add(premium));
            }
            if (context.includes(BUSINESS_COMMISSION) && policy.getCommissionCents() != null && policy.getCommissionCents() > 0) {
                BigDecimal commission = centsToYuan(policy.getCommissionCents());
                accumulator.commissionExpenseTotal = accumulator.commissionExpenseTotal.add(commission);
                // 保单没有单独结算状态，成交并生效即按待结算佣金纳入，后续结算模块可更新该口径。
                accumulator.commissionPendingAmount = accumulator.commissionPendingAmount.add(commission);
                recordCommissionExpense(accumulator, java.sql.Date.valueOf(policy.getEffectiveDate()), commission);
            }
        }
    }

    /**
     * 配件订单金额在主表，销量在明细表，因此先统计订单金额，再二次扫描明细汇总件数。
     */
    private void processAccessoryOrders(QueryContext context, OverviewAccumulator accumulator) {
        if (!context.includes(BUSINESS_ACCESSORY)) {
            return;
        }
        List<DistAccessoryOrder> orders = distAccessoryOrderService.list(new LambdaQueryWrapper<DistAccessoryOrder>()
            .select(DistAccessoryOrder::getId, DistAccessoryOrder::getUserId, DistAccessoryOrder::getOrderStatus,
                DistAccessoryOrder::getPayAmount, DistAccessoryOrder::getCreateTime)
            .ge(DistAccessoryOrder::getCreateTime, context.beginTime)
            .lt(DistAccessoryOrder::getCreateTime, context.endTimeExclusive));
        if (orders.isEmpty()) {
            return;
        }
        Set<Long> userIds = orders.stream().map(DistAccessoryOrder::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, DistUser> userMap = loadUserMap(userIds);

        List<Long> matchedOrderIds = new ArrayList<>();
        for (DistAccessoryOrder order : orders) {
            DistUser user = resolveMatchedUser(context, order.getUserId(), userMap);
            if (user == null || isCancelledAccessoryOrder(order)) {
                continue;
            }
            matchedOrderIds.add(order.getId());
            addLevelRecord(accumulator, user);
            BigDecimal payAmount = nullSafe(order.getPayAmount());
            accumulator.accessoryOrderCount++;
            accumulator.accessorySalesAmount = accumulator.accessorySalesAmount.add(payAmount);
            mergeBusinessAmount(accumulator, BUSINESS_ACCESSORY, payAmount);
            DistReportTrendVO trend = resolveTrend(accumulator, order.getCreateTime());
            trend.setAccessoryOrderCount(trend.getAccessoryOrderCount() + 1);
            trend.setAccessorySalesAmount(trend.getAccessorySalesAmount().add(payAmount));
        }
        if (matchedOrderIds.isEmpty()) {
            return;
        }
        List<DistAccessoryOrderItem> items = distAccessoryOrderItemService.list(new LambdaQueryWrapper<DistAccessoryOrderItem>()
            .select(DistAccessoryOrderItem::getOrderId, DistAccessoryOrderItem::getQuantity)
            .in(DistAccessoryOrderItem::getOrderId, matchedOrderIds));
        Map<Long, Long> quantityMap = new LinkedHashMap<>();
        for (DistAccessoryOrderItem item : items) {
            quantityMap.merge(item.getOrderId(), item.getQuantity() == null ? 0L : item.getQuantity().longValue(), Long::sum);
        }
        long totalUnits = matchedOrderIds.stream().map(quantityMap::get).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        accumulator.accessorySalesUnits += totalUnits;

        Map<Long, DistAccessoryOrder> orderMap = orders.stream()
            .filter(item -> matchedOrderIds.contains(item.getId()))
            .collect(Collectors.toMap(DistAccessoryOrder::getId, item -> item));
        for (Long orderId : matchedOrderIds) {
            Long quantity = quantityMap.get(orderId);
            if (quantity == null) {
                continue;
            }
            DistAccessoryOrder order = orderMap.get(orderId);
            if (order == null) {
                continue;
            }
            DistReportTrendVO trend = resolveTrend(accumulator, order.getCreateTime());
            trend.setAccessorySalesUnits(trend.getAccessorySalesUnits() + quantity);
        }
    }

    /**
     * 充电业务既要做用户权限过滤，也要做站点区域过滤，只有两者都命中才纳入统计。
     */
    private void processChargingOrders(QueryContext context, OverviewAccumulator accumulator) {
        if (!context.includes(BUSINESS_CHARGING)) {
            return;
        }
        List<DistChargingOrder> orders = distChargingOrderService.list(new LambdaQueryWrapper<DistChargingOrder>()
            .select(DistChargingOrder::getId, DistChargingOrder::getUserId, DistChargingOrder::getStationId,
                DistChargingOrder::getOrderStatus, DistChargingOrder::getPayStatus, DistChargingOrder::getTotalAmount,
                DistChargingOrder::getElectricityKwh, DistChargingOrder::getCreateTime)
            .ge(DistChargingOrder::getCreateTime, context.beginTime)
            .lt(DistChargingOrder::getCreateTime, context.endTimeExclusive));
        if (orders.isEmpty()) {
            return;
        }
        Set<Long> userIds = orders.stream().map(DistChargingOrder::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> stationIds = orders.stream().map(DistChargingOrder::getStationId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, DistUser> userMap = loadUserMap(userIds);
        Map<Long, DistChargingStation> stationMap = loadChargingStationMap(stationIds);

        for (DistChargingOrder order : orders) {
            DistUser user = resolveMatchedUser(context, order.getUserId(), userMap);
            DistChargingStation station = stationMap.get(order.getStationId());
            if (user == null || !matchesStationFilters(context, station) || isCancelledChargingOrder(order)) {
                continue;
            }
            addLevelRecord(accumulator, user);
            accumulator.chargingOrderCount++;
            BigDecimal revenue = isPaidChargingOrder(order) ? nullSafe(order.getTotalAmount()) : BigDecimal.ZERO;
            accumulator.chargingRevenue = accumulator.chargingRevenue.add(revenue);
            accumulator.chargingElectricityKwh = accumulator.chargingElectricityKwh.add(nullSafe(order.getElectricityKwh()));
            mergeBusinessAmount(accumulator, BUSINESS_CHARGING, revenue);
            DistReportTrendVO trend = resolveTrend(accumulator, order.getCreateTime());
            trend.setChargingOrderCount(trend.getChargingOrderCount() + 1);
            trend.setChargingRevenue(trend.getChargingRevenue().add(revenue));
        }
    }

    /**
     * 维修和救援在报表上同属售后大类，但又要保留各自独立数量，因此共用一套售后累计逻辑。
     */
    private void processAfterSaleOrders(QueryContext context, OverviewAccumulator accumulator) {
        if (!context.includes(BUSINESS_AFTER_SALE)) {
            return;
        }
        List<DistMaintenanceOrder> maintenanceOrders = distMaintenanceOrderService.list(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .select(DistMaintenanceOrder::getId, DistMaintenanceOrder::getUserId, DistMaintenanceOrder::getOrderStatus,
                DistMaintenanceOrder::getTotalAmount, DistMaintenanceOrder::getCreateTime)
            .ge(DistMaintenanceOrder::getCreateTime, context.beginTime)
            .lt(DistMaintenanceOrder::getCreateTime, context.endTimeExclusive));
        List<DistRescueOrder> rescueOrders = distRescueOrderService.list(new LambdaQueryWrapper<DistRescueOrder>()
            .select(DistRescueOrder::getId, DistRescueOrder::getUserId, DistRescueOrder::getOrderStatus,
                DistRescueOrder::getTotalAmount, DistRescueOrder::getCreateTime)
            .ge(DistRescueOrder::getCreateTime, context.beginTime)
            .lt(DistRescueOrder::getCreateTime, context.endTimeExclusive));

        Set<Long> userIds = new LinkedHashSet<>();
        maintenanceOrders.stream().map(DistMaintenanceOrder::getUserId).filter(Objects::nonNull).forEach(userIds::add);
        rescueOrders.stream().map(DistRescueOrder::getUserId).filter(Objects::nonNull).forEach(userIds::add);
        Map<Long, DistUser> userMap = loadUserMap(userIds);

        for (DistMaintenanceOrder order : maintenanceOrders) {
            DistUser user = resolveMatchedUser(context, order.getUserId(), userMap);
            if (user == null || isCancelledMaintenanceOrder(order)) {
                continue;
            }
            recordAfterSaleOrder(accumulator, user, order.getCreateTime(), nullSafe(order.getTotalAmount()), true);
        }
        for (DistRescueOrder order : rescueOrders) {
            DistUser user = resolveMatchedUser(context, order.getUserId(), userMap);
            if (user == null || isCancelledRescueOrder(order)) {
                continue;
            }
            recordAfterSaleOrder(accumulator, user, order.getCreateTime(), nullSafe(order.getTotalAmount()), false);
        }
    }

    /**
     * 推荐转介绍与佣金支出虽然来自不同表，但在报表中并排展示，因此这里一并汇总。
     */
    private void processReferralData(QueryContext context, OverviewAccumulator accumulator) {
        if (context.includes(BUSINESS_REFERRAL)) {
            List<DistReferralRecord> records = distReferralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
                .select(DistReferralRecord::getId, DistReferralRecord::getReferrerId, DistReferralRecord::getStatus,
                    DistReferralRecord::getTotalBonusCents, DistReferralRecord::getCreateTime)
                .ge(DistReferralRecord::getCreateTime, context.beginTime)
                .lt(DistReferralRecord::getCreateTime, context.endTimeExclusive));
            Set<Long> userIds = records.stream().map(DistReferralRecord::getReferrerId).filter(Objects::nonNull).collect(Collectors.toSet());
            Map<Long, DistUser> userMap = loadUserMap(userIds);
            for (DistReferralRecord record : records) {
                DistUser user = resolveMatchedUser(context, record.getReferrerId(), userMap);
                if (user == null || REFERRAL_STATUS_CANCELLED.equals(record.getStatus())) {
                    continue;
                }
                addLevelRecord(accumulator, user);
                BigDecimal rewardAmount = centsToYuan(record.getTotalBonusCents());
                accumulator.referralRecordCount++;
                accumulator.referralRewardAmount = accumulator.referralRewardAmount.add(rewardAmount);
                mergeBusinessAmount(accumulator, BUSINESS_REFERRAL, rewardAmount);
                if (REFERRAL_STATUS_COMPLETED.equals(record.getStatus())) {
                    accumulator.referralCompletedCount++;
                }
                DistReportTrendVO trend = resolveTrend(accumulator, record.getCreateTime());
                trend.setReferralCount(trend.getReferralCount() + 1);
            }
        }

        if (!context.includes(BUSINESS_COMMISSION)) {
            return;
        }
        List<DistReferralIncomeDetail> incomeDetails = distReferralIncomeDetailService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .select(DistReferralIncomeDetail::getId, DistReferralIncomeDetail::getUserId,
                DistReferralIncomeDetail::getAmountCents, DistReferralIncomeDetail::getIncomeStatus,
                DistReferralIncomeDetail::getCreateTime)
            .ge(DistReferralIncomeDetail::getCreateTime, context.beginTime)
            .lt(DistReferralIncomeDetail::getCreateTime, context.endTimeExclusive));
        Set<Long> userIds = incomeDetails.stream().map(DistReferralIncomeDetail::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, DistUser> userMap = loadUserMap(userIds);
        for (DistReferralIncomeDetail detail : incomeDetails) {
            DistUser user = resolveMatchedUser(context, detail.getUserId(), userMap);
            if (user == null) {
                continue;
            }
            addLevelRecord(accumulator, user);
            BigDecimal amount = centsToYuan(detail.getAmountCents());
            accumulator.commissionExpenseTotal = accumulator.commissionExpenseTotal.add(amount);
            if (REFERRAL_SETTLE_SETTLED.equals(detail.getIncomeStatus())) {
                accumulator.commissionSettledAmount = accumulator.commissionSettledAmount.add(amount);
            } else if (REFERRAL_SETTLE_PENDING.equals(detail.getIncomeStatus()) || REFERRAL_SETTLE_AVAILABLE.equals(detail.getIncomeStatus())) {
                accumulator.commissionPendingAmount = accumulator.commissionPendingAmount.add(amount);
            }
            recordCommissionExpense(accumulator, detail.getCreateTime(), amount);
        }
    }

    /**
     * 股权/期权金额和授予股数属于不同计量单位，需要同时累计不同维度的指标。
     */
    private void processEquityData(QueryContext context, OverviewAccumulator accumulator) {
        if (!context.includes(BUSINESS_EQUITY)) {
            return;
        }
        List<DistEquityGrant> grants = distEquityGrantService.list(new LambdaQueryWrapper<DistEquityGrant>()
            .select(DistEquityGrant::getId, DistEquityGrant::getTargetUserId, DistEquityGrant::getEquityAmount,
                DistEquityGrant::getOptionAmount, DistEquityGrant::getShareQuantity, DistEquityGrant::getCreateTime)
            .ge(DistEquityGrant::getCreateTime, context.beginTime)
            .lt(DistEquityGrant::getCreateTime, context.endTimeExclusive));
        Set<Long> userIds = grants.stream().map(DistEquityGrant::getTargetUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, DistUser> userMap = loadUserMap(userIds);

        for (DistEquityGrant grant : grants) {
            DistUser user = resolveMatchedUser(context, grant.getTargetUserId(), userMap);
            if (user == null) {
                continue;
            }
            addLevelRecord(accumulator, user);
            accumulator.equityGrantCount++;
            BigDecimal equityAmount = nullSafe(grant.getEquityAmount());
            BigDecimal optionAmount = nullSafe(grant.getOptionAmount());
            accumulator.equityGrantAmount = accumulator.equityGrantAmount.add(equityAmount);
            accumulator.optionGrantAmount = accumulator.optionGrantAmount.add(optionAmount);
            accumulator.shareGrantQuantity = accumulator.shareGrantQuantity.add(nullSafe(grant.getShareQuantity()));
            mergeBusinessAmount(accumulator, BUSINESS_EQUITY, equityAmount.add(optionAmount));
            DistReportTrendVO trend = resolveTrend(accumulator, grant.getCreateTime());
            trend.setEquityGrantCount(trend.getEquityGrantCount() + 1);
        }
    }

    private Map<Long, CarOrderInfo> loadCarOrderInfoMap(Set<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return carOrderInfoService.list(new LambdaQueryWrapper<CarOrderInfo>()
                .select(CarOrderInfo::getOrderId, CarOrderInfo::getLoanAmountCents,
                    CarOrderInfo::getInsuranceExpireDate, CarOrderInfo::getCurrentStep)
                .in(CarOrderInfo::getOrderId, orderIds))
            .stream()
            .collect(Collectors.toMap(CarOrderInfo::getOrderId, item -> item, (left, right) -> left));
    }

    private Map<Long, DistUser> loadUserMap(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distUserService.listByIds(userIds).stream()
            .collect(Collectors.toMap(DistUser::getId, item -> item, (left, right) -> left));
    }

    private Map<Long, DistChargingStation> loadChargingStationMap(Collection<Long> stationIds) {
        if (stationIds == null || stationIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distChargingStationService.listByIds(stationIds).stream()
            .collect(Collectors.toMap(DistChargingStation::getId, item -> item, (left, right) -> left));
    }

    /**
     * 统一处理“当前用户是否在查询权限内、是否满足层级和区域筛选”的判定逻辑。
     */
    private DistUser resolveMatchedUser(QueryContext context, Long userId, Map<Long, DistUser> userMap) {
        if (!withinScopeByUser(context, userId)) {
            return null;
        }
        DistUser user = userMap.get(userId);
        return matchesUserFilters(context, user) ? user : null;
    }

    private void mergeBusinessAmount(OverviewAccumulator accumulator, String businessType, BigDecimal amount) {
        accumulator.businessAmountMap.merge(businessType, amount, BigDecimal::add);
    }

    private DistReportTrendVO resolveTrend(OverviewAccumulator accumulator, Date createTime) {
        return accumulator.getTrend(resolveStatDate(createTime));
    }

    private void recordCommissionExpense(OverviewAccumulator accumulator, Date createTime, BigDecimal amount) {
        mergeBusinessAmount(accumulator, BUSINESS_COMMISSION, amount);
        DistReportTrendVO trend = resolveTrend(accumulator, createTime);
        trend.setCommissionExpenseAmount(trend.getCommissionExpenseAmount().add(amount));
    }

    /**
     * 更新售后总量和售后收入，同时保留维修/救援子类计数供前端细分展示。
     */
    private void recordAfterSaleOrder(OverviewAccumulator accumulator, DistUser user, Date createTime,
                                      BigDecimal totalAmount, boolean maintenanceOrder) {
        addLevelRecord(accumulator, user);
        if (maintenanceOrder) {
            accumulator.maintenanceOrderCount++;
        } else {
            accumulator.rescueOrderCount++;
        }
        accumulator.afterSaleOrderCount++;
        accumulator.afterSaleRevenue = accumulator.afterSaleRevenue.add(totalAmount);
        mergeBusinessAmount(accumulator, BUSINESS_AFTER_SALE, totalAmount);
        DistReportTrendVO trend = resolveTrend(accumulator, createTime);
        trend.setAfterSaleOrderCount(trend.getAfterSaleOrderCount() + 1);
        trend.setAfterSaleRevenue(trend.getAfterSaleRevenue().add(totalAmount));
    }

    /**
     * 将订单流转累计值转换成图表项，避免前端自己理解订单状态和展示顺序。
     */
    private List<DistReportSeriesItemVO> buildOrderFlowStats(OverviewAccumulator accumulator) {
        if (!accumulator.context.includes(BUSINESS_NEW_CAR)) {
            return Collections.emptyList();
        }
        List<String> order = List.of("待处理", "处理中", "已完成", "已取消");
        List<DistReportSeriesItemVO> items = new ArrayList<>();
        for (String name : order) {
            DistReportSeriesItemVO item = new DistReportSeriesItemVO();
            long count = accumulator.orderFlowCount.getOrDefault(name, 0L);
            item.setName(name);
            item.setCount(count);
            item.setValue(BigDecimal.valueOf(count));
            items.add(item);
        }
        return items;
    }

    /**
     * 按固定顺序输出各业务板块构成数据，保证图表和导出文件始终顺序一致。
     */
    private List<DistReportSeriesItemVO> buildBusinessComposition(OverviewAccumulator accumulator) {
        List<DistReportSeriesItemVO> items = new ArrayList<>();
        for (String businessType : ALL_BUSINESS_TYPES) {
            if (!accumulator.context.includes(businessType)) {
                continue;
            }
            DistReportSeriesItemVO item = new DistReportSeriesItemVO();
            item.setName(resolveBusinessName(businessType));
            item.setAmount(scale(accumulator.businessAmountMap.getOrDefault(businessType, BigDecimal.ZERO)));
            item.setValue(item.getAmount());
            item.setNote("金额口径");
            items.add(item);
        }
        return items;
    }

    /**
     * 将层级累计结果转成图表项，并自动跳过数量为 0 的层级，避免返回冗余数据。
     */
    private List<DistReportSeriesItemVO> buildLevelDistribution(OverviewAccumulator accumulator) {
        List<DistReportSeriesItemVO> items = new ArrayList<>();
        for (DistUserLevel level : List.of(
            DistUserLevel.ADMIN,
            DistUserLevel.PROVINCE_AGENT,
            DistUserLevel.CITY_AGENT,
            DistUserLevel.DISTRICT_AGENT,
            DistUserLevel.STORE,
            DistUserLevel.SALESMAN,
            DistUserLevel.OWNER
        )) {
            long count = accumulator.levelCount.getOrDefault(level, 0L);
            if (count == 0L) {
                continue;
            }
            DistReportSeriesItemVO item = new DistReportSeriesItemVO();
            item.setName(resolveLevelName(level));
            item.setCount(count);
            item.setValue(BigDecimal.valueOf(count));
            items.add(item);
        }
        return items;
    }

    /**
     * 把时间范围、区域、层级、业务类型、权限范围等条件收敛成统一查询上下文。
     */
    private QueryContext buildContext(DistReportQueryDTO queryDTO) {
        LocalDate endDate = parseDate(queryDTO.getEndDate(), LocalDate.now());
        LocalDate beginDate = parseDate(queryDTO.getBeginDate(), endDate.minusDays(29));
        if (beginDate.isAfter(endDate)) {
            LocalDate temp = beginDate;
            beginDate = endDate;
            endDate = temp;
        }
        Set<String> businessTypes = normalizeBusinessTypes(queryDTO.getBusinessTypes());
        List<Long> scopedUserIds = distAccessScopeService.resolveScopedUserIds(true);
        return new QueryContext(
            beginDate,
            endDate,
            toDate(beginDate.atStartOfDay()),
            toDate(endDate.plusDays(1).atStartOfDay()),
            safeTrim(queryDTO.getProvinceName()),
            safeTrim(queryDTO.getCityName()),
            safeTrim(queryDTO.getDistrictName()),
            queryDTO.getLevel(),
            businessTypes,
            scopedUserIds,
            !distAccessScopeService.hasFullAccess() && scopedUserIds != null && scopedUserIds.isEmpty()
        );
    }

    private Set<String> normalizeBusinessTypes(List<String> businessTypes) {
        if (businessTypes == null || businessTypes.isEmpty()) {
            return new LinkedHashSet<>(ALL_BUSINESS_TYPES);
        }
        return businessTypes.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(ALL_BUSINESS_TYPES::contains)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private boolean withinScopeByUser(QueryContext context, Long userId) {
        return distAccessScopeService.hasFullAccess() || context.scopedUserIds == null || context.scopedUserIds.contains(userId);
    }

    private boolean matchesUserFilters(QueryContext context, DistUser user) {
        if (context.level != null) {
            if (user == null || user.getLevel() == null || !Objects.equals(user.getLevel().getCode(), context.level)) {
                return false;
            }
        }
        if (StringUtils.isEmpty(context.provinceName) && StringUtils.isEmpty(context.cityName) && StringUtils.isEmpty(context.districtName)) {
            return true;
        }
        if (user == null) {
            return false;
        }
        return matchesRegion(context.provinceName, user.getProvinceName())
            && matchesRegion(context.cityName, user.getCityName())
            && matchesRegion(context.districtName, user.getDistrictName());
    }

    private boolean matchesStationFilters(QueryContext context, DistChargingStation station) {
        if (StringUtils.isEmpty(context.provinceName) && StringUtils.isEmpty(context.cityName) && StringUtils.isEmpty(context.districtName)) {
            return true;
        }
        if (station == null) {
            return false;
        }
        return matchesRegion(context.provinceName, station.getProvince())
            && matchesRegion(context.cityName, station.getCity())
            && matchesRegion(context.districtName, station.getDistrict());
    }

    private boolean matchesRegion(String queryValue, String actualValue) {
        if (StringUtils.isEmpty(queryValue)) {
            return true;
        }
        if (StringUtils.isEmpty(actualValue)) {
            return false;
        }
        return actualValue.toLowerCase(Locale.ROOT).contains(queryValue.toLowerCase(Locale.ROOT));
    }

    private boolean isDelivered(CarOrder order) {
        return order != null && (order.getDeliveredTime() != null || CarOrderStatus.COMPLETED.equals(order.getOrderStatus()));
    }

    private boolean isCancelledAccessoryOrder(DistAccessoryOrder order) {
        return order != null && distAccessoryOrderService.isCancelledStatus(order.getOrderStatus());
    }

    private boolean isCancelledChargingOrder(DistChargingOrder order) {
        return order != null && OrderStatus.CANCELED.equals(order.getOrderStatus());
    }

    private boolean isPaidChargingOrder(DistChargingOrder order) {
        return order != null && (PayStatus.PAID.equals(order.getPayStatus()) || OrderStatus.COMPLETED.equals(order.getOrderStatus()));
    }

    private boolean isCancelledMaintenanceOrder(DistMaintenanceOrder order) {
        return order != null && distMaintenanceOrderService.isCancelledStatus(order.getOrderStatus());
    }

    private boolean isCancelledRescueOrder(DistRescueOrder order) {
        return order != null && distRescueOrderService.isCancelledStatus(order.getOrderStatus());
    }

    private void addLevelRecord(OverviewAccumulator accumulator, DistUser user) {
        if (user == null || user.getLevel() == null) {
            return;
        }
        accumulator.levelCount.merge(user.getLevel(), 1L, Long::sum);
    }

    private String resolveCarOrderFlowName(CarOrderStatus status) {
        if (status == null) {
            return "未知";
        }
        if (CarOrderStatus.PENDING.equals(status)) {
            return "待处理";
        }
        if (CarOrderStatus.PROCESSING.equals(status)) {
            return "处理中";
        }
        if (CarOrderStatus.COMPLETED.equals(status)) {
            return "已完成";
        }
        if (CarOrderStatus.CANCELED.equals(status)) {
            return "已取消";
        }
        return status.getMessage();
    }

    private String resolveBusinessName(String businessType) {
        return switch (businessType) {
            case BUSINESS_NEW_CAR -> "新车";
            case BUSINESS_ACCESSORY -> "配件";
            case BUSINESS_CHARGING -> "充电";
            case BUSINESS_AFTER_SALE -> "售后";
            case BUSINESS_REFERRAL -> "转介绍";
            case BUSINESS_COMMISSION -> "佣金";
            case BUSINESS_EQUITY -> "股权期权";
            default -> businessType;
        };
    }

    private String resolveLevelName(DistUserLevel level) {
        return level == null ? "-" : level.getMessage();
    }

    private LocalDate parseDate(String value, LocalDate fallback) {
        if (StringUtils.isEmpty(value)) {
            return fallback;
        }
        try {
            return LocalDate.parse(value, DATE_FORMATTER);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private String resolveStatDate(Date date) {
        if (date == null) {
            return DATE_FORMATTER.format(LocalDate.now());
        }
        return DATE_FORMATTER.format(Instant.ofEpochMilli(date.getTime()).atZone(ZoneId.systemDefault()).toLocalDate());
    }

    private Date toDate(LocalDateTime localDateTime) {
        return Date.from(localDateTime.atZone(ZoneId.systemDefault()).toInstant());
    }

    private BigDecimal centsToYuan(Long cents) {
        if (cents == null) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(cents).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal nullSafe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal scale(BigDecimal value) {
        return scale(value, 2);
    }

    private BigDecimal scale(BigDecimal value, int scale) {
        return (value == null ? BigDecimal.ZERO : value).setScale(scale, RoundingMode.HALF_UP);
    }

    private String safeTrim(String value) {
        return value == null ? null : value.trim();
    }

    /**
     * 报表聚合流程共享的只读查询上下文。
     */
    private static final class QueryContext {
        private final LocalDate beginDate;
        private final LocalDate endDate;
        private final Date beginTime;
        private final Date endTimeExclusive;
        private final String provinceName;
        private final String cityName;
        private final String districtName;
        private final Integer level;
        private final Set<String> businessTypes;
        private final List<Long> scopedUserIds;
        private final boolean noDataScope;

        private QueryContext(LocalDate beginDate, LocalDate endDate, Date beginTime, Date endTimeExclusive,
                             String provinceName, String cityName, String districtName, Integer level,
                             Set<String> businessTypes, List<Long> scopedUserIds, boolean noDataScope) {
            this.beginDate = beginDate;
            this.endDate = endDate;
            this.beginTime = beginTime;
            this.endTimeExclusive = endTimeExclusive;
            this.provinceName = provinceName;
            this.cityName = cityName;
            this.districtName = districtName;
            this.level = level;
            this.businessTypes = businessTypes;
            this.scopedUserIds = scopedUserIds;
            this.noDataScope = noDataScope;
        }

        private boolean includes(String businessType) {
            return businessTypes.contains(businessType);
        }

        private boolean noDataScope() {
            return noDataScope;
        }

        private String filterSummary() {
            List<String> parts = new ArrayList<>();
            parts.add(beginDate.format(DATE_FORMATTER) + " 至 " + endDate.format(DATE_FORMATTER));
            if (StringUtils.isNotEmpty(provinceName) || StringUtils.isNotEmpty(cityName) || StringUtils.isNotEmpty(districtName)) {
                StringBuilder region = new StringBuilder();
                if (StringUtils.isNotEmpty(provinceName)) {
                    region.append(provinceName);
                }
                if (StringUtils.isNotEmpty(cityName)) {
                    if (region.length() > 0) {
                        region.append("/");
                    }
                    region.append(cityName);
                }
                if (StringUtils.isNotEmpty(districtName)) {
                    if (region.length() > 0) {
                        region.append("/");
                    }
                    region.append(districtName);
                }
                parts.add("区域:" + region);
            } else {
                parts.add("区域:全网");
            }
            if (level != null) {
                parts.add("层级:" + level);
            } else {
                parts.add("层级:全部");
            }
            parts.add("业务:" + businessTypes.stream().map(this::resolveBusinessName).collect(Collectors.joining("、")));
            return String.join(" | ", parts);
        }

        private String resolveBusinessName(String businessType) {
            return switch (businessType) {
                case BUSINESS_NEW_CAR -> "新车";
                case BUSINESS_ACCESSORY -> "配件";
                case BUSINESS_CHARGING -> "充电";
                case BUSINESS_AFTER_SALE -> "售后";
                case BUSINESS_REFERRAL -> "转介绍";
                case BUSINESS_COMMISSION -> "佣金";
                case BUSINESS_EQUITY -> "股权期权";
                default -> businessType;
            };
        }
    }

    /**
     * 报表聚合阶段使用的可变累加器，各业务域扫描时都往这里写统计结果。
     */
    private static final class OverviewAccumulator {
        private final QueryContext context;
        private long newCarSalesCount;
        private BigDecimal newCarSalesAmount = BigDecimal.ZERO;
        private long newCarDeliveredCount;
        private long financeOrderCount;
        private BigDecimal financeLoanAmount = BigDecimal.ZERO;
        private long insuranceRecordCount;
        private BigDecimal insurancePremiumAmount = BigDecimal.ZERO;
        private long licenseAuditCount;
        private long accessoryOrderCount;
        private long accessorySalesUnits;
        private BigDecimal accessorySalesAmount = BigDecimal.ZERO;
        private long chargingOrderCount;
        private BigDecimal chargingRevenue = BigDecimal.ZERO;
        private BigDecimal chargingElectricityKwh = BigDecimal.ZERO;
        private long afterSaleOrderCount;
        private long maintenanceOrderCount;
        private long rescueOrderCount;
        private BigDecimal afterSaleRevenue = BigDecimal.ZERO;
        private long referralRecordCount;
        private long referralCompletedCount;
        private BigDecimal referralRewardAmount = BigDecimal.ZERO;
        private BigDecimal commissionExpenseTotal = BigDecimal.ZERO;
        private BigDecimal commissionPendingAmount = BigDecimal.ZERO;
        private BigDecimal commissionSettledAmount = BigDecimal.ZERO;
        private long equityGrantCount;
        private BigDecimal equityGrantAmount = BigDecimal.ZERO;
        private BigDecimal optionGrantAmount = BigDecimal.ZERO;
        private BigDecimal shareGrantQuantity = BigDecimal.ZERO;
        private final Map<String, Long> orderFlowCount = new LinkedHashMap<>();
        private final Map<String, BigDecimal> businessAmountMap = new LinkedHashMap<>();
        private final Map<DistUserLevel, Long> levelCount = new EnumMap<>(DistUserLevel.class);
        private final LinkedHashMap<String, DistReportTrendVO> trendMap = new LinkedHashMap<>();

        private OverviewAccumulator(QueryContext context) {
            this.context = context;
            LocalDate current = context.beginDate;
            while (!current.isAfter(context.endDate)) {
                String statDate = current.format(DATE_FORMATTER);
                trendMap.put(statDate, createTrend(statDate));
                current = current.plusDays(1);
            }
        }

        private DistReportTrendVO getTrend(String statDate) {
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
}
