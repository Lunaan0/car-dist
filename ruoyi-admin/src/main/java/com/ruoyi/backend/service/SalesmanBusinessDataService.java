package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.dto.SalesmanCommissionIncomeQueryDTO;
import com.ruoyi.backend.entity.dto.SalesmanBusinessDataQueryDTO;
import com.ruoyi.backend.entity.vo.SalesmanBusinessDataVO;
import com.ruoyi.backend.entity.vo.SalesmanCommissionIncomeSummaryVO;
import com.ruoyi.backend.entity.vo.AppFinanceLedgerVO;
import com.ruoyi.backend.mapper.SalesmanBusinessDataMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 业务员营业数据查询服务。
 *
 * <p>所有明细以财务台账中已冻结的受益人为边界，覆盖新车、保险、配件、客户转介绍、充电和售后。
 * 佣金不会按当前配置重算，避免规则调整后与结算结果不一致。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesmanBusinessDataService {

    private static final String BUSINESS_TYPE_CAR_SALE = "new_car";
    private static final String BUSINESS_TYPE_INSURANCE = "insurance";
    private static final String BUSINESS_TYPE_ACCESSORY_SALE = "accessory";
    private static final String BUSINESS_TYPE_CUSTOMER_REFERRAL = "customer_referral";
    private static final String BUSINESS_TYPE_CHARGING = "charging";
    private static final String BUSINESS_TYPE_AFTER_SALE = "after_sale";

    private final SalesmanBusinessDataMapper salesmanBusinessDataMapper;
    private final SalesmanStoreAccessService salesmanStoreAccessService;

    public SalesmanBusinessDataVO getBusinessData(Long salesmanId, SalesmanBusinessDataQueryDTO queryDTO) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        // 查询接口只读取已冻结的本人台账，绝不能触发全量佣金计算、冲正或任何财务状态写入。
        QueryWindow queryWindow = queryWindow(queryDTO);
        List<SalesmanBusinessDataVO.BusinessTypeStatisticsVO> statistics = salesmanBusinessDataMapper.selectStatistics(
            salesmanId, queryWindow.startTime, queryWindow.endTimeExclusive);
        return SalesmanBusinessDataVO.builder()
            .startDate(queryWindow.startDate)
            .endDate(queryWindow.endDate)
            .transactionAmountCents(sumTransactionAmounts(statistics))
            .transactionOrderCount(sumTransactionOrderCounts(statistics))
            .commissionAmountCents(sumCommissionAmounts(statistics))
            // 不同业务类型的客户可能重叠，总成交客户数必须单独按联合订单集去重，不能相加分类结果。
            .transactionCustomerCount(salesmanBusinessDataMapper.countDistinctCustomers(
                salesmanId, queryWindow.startTime, queryWindow.endTimeExclusive))
            .businessTypeStatistics(completeBusinessTypeStatistics(statistics))
            .build();
    }

    public IPage<SalesmanBusinessDataVO.BusinessDetailVO> listBusinessDetails(Long salesmanId,
                                                                                SalesmanBusinessDataQueryDTO queryDTO) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        // 明细页没有日期控件，未传日期时查询最近一年；显式日期仍严格使用客户端选择的区间。
        // 该查询保持纯读取，订单完成后的入账由订单事件或财务补偿任务负责。
        QueryWindow queryWindow = detailQueryWindow(queryDTO);
        int pageNum = PageUtils.normalizePageNum(queryDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(queryDTO.getPageSize(), 20, 100);
        String businessType = normalizeBusinessType(queryDTO.getBusinessType());
        String ledgerStatus = normalizeLedgerStatus(queryDTO.getLedgerStatus());
        long total = salesmanBusinessDataMapper.countDetails(salesmanId,
            queryWindow.startTime, queryWindow.endTimeExclusive, businessType, ledgerStatus);
        long offset = (long) (pageNum - 1) * pageSize;
        Page<SalesmanBusinessDataVO.BusinessDetailVO> page = new Page<>(pageNum, pageSize, total);
        page.setRecords(offset >= total ? Collections.emptyList() : salesmanBusinessDataMapper.selectDetailPage(
            salesmanId, queryWindow.startTime, queryWindow.endTimeExclusive, businessType, ledgerStatus, offset, pageSize));
        return page;
    }

    /**
     * 佣金收益页的原始台账查询。
     * <p>不解析快照、不计算汇总；常规佣金的层级保留在 {@code snapshotJson.roleLevel}，交付服务费等无该字段的记录由客户端显示为“无分级”。</p>
     */
    public IPage<AppFinanceLedgerVO> listCommissionIncomeLedgers(Long salesmanId,
                                                                   SalesmanCommissionIncomeQueryDTO queryDTO) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        int pageNum = PageUtils.normalizePageNum(queryDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(queryDTO.getPageSize(), 20, 100);
        long total = salesmanBusinessDataMapper.countCommissionIncomeLedgers(salesmanId, queryDTO.getLedgerStatus());
        Page<AppFinanceLedgerVO> page = new Page<>(pageNum, pageSize, total);
        long offset = (long) (pageNum - 1) * pageSize;
        page.setRecords(offset >= total ? Collections.emptyList() : salesmanBusinessDataMapper.selectCommissionIncomeLedgerPage(
            salesmanId, queryDTO.getLedgerStatus(), offset, pageSize));
        return page;
    }

    /**
     * 查询佣金页顶部及分类卡片需要的汇总值。
     *
     * <p>汇总对象与明细对象使用同一个受益人边界，防止前端出现“汇总是全站、明细是本人”的
     * 数据越权问题。该方法仅执行 SQL 聚合，不调用财务中心的同步或提现流程。</p>
     */
    public SalesmanCommissionIncomeSummaryVO getCommissionIncomeSummary(Long salesmanId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        SalesmanCommissionIncomeSummaryVO result = salesmanBusinessDataMapper.selectCommissionIncomeSummary(salesmanId);
        if (result == null) {
            result = new SalesmanCommissionIncomeSummaryVO();
        }
        result.setPendingAmountCents(zeroIfNull(result.getPendingAmountCents()));
        result.setPendingFinanceAmountCents(zeroIfNull(result.getPendingFinanceAmountCents()));
        result.setAvailableAmountCents(zeroIfNull(result.getAvailableAmountCents()));
        result.setWithdrawingAmountCents(zeroIfNull(result.getWithdrawingAmountCents()));
        result.setWithdrawnAmountCents(zeroIfNull(result.getWithdrawnAmountCents()));
        result.setSettledAmountCents(zeroIfNull(result.getSettledAmountCents()));
        result.setIncomeTypes(salesmanBusinessDataMapper.selectCommissionIncomeTypeSummaries(salesmanId));
        result.setRegularCommissionLevels(salesmanBusinessDataMapper.selectRegularCommissionLevelSummaries(salesmanId));
        return result;
    }

    private List<SalesmanBusinessDataVO.BusinessTypeStatisticsVO> completeBusinessTypeStatistics(
        List<SalesmanBusinessDataVO.BusinessTypeStatisticsVO> statistics) {
        SalesmanBusinessDataVO.BusinessTypeStatisticsVO carSale = findStatistics(BUSINESS_TYPE_CAR_SALE, statistics);
        SalesmanBusinessDataVO.BusinessTypeStatisticsVO accessorySale = findStatistics(BUSINESS_TYPE_ACCESSORY_SALE, statistics);
        return List.of(carSale, findStatistics(BUSINESS_TYPE_INSURANCE, statistics), accessorySale,
            findStatistics(BUSINESS_TYPE_CUSTOMER_REFERRAL, statistics),
            findStatistics(BUSINESS_TYPE_CHARGING, statistics),
            findStatistics(BUSINESS_TYPE_AFTER_SALE, statistics));
    }

    private SalesmanBusinessDataVO.BusinessTypeStatisticsVO findStatistics(String businessType,
                                                                              List<SalesmanBusinessDataVO.BusinessTypeStatisticsVO> statistics) {
        return statistics.stream().filter(item -> businessType.equals(item.getBusinessType())).findFirst()
            .orElseGet(() -> SalesmanBusinessDataVO.BusinessTypeStatisticsVO.builder()
                .businessType(businessType).transactionAmountCents(0L).transactionOrderCount(0L)
                .transactionCustomerCount(0L).commissionAmountCents(0L).build());
    }

    private long sumTransactionAmounts(List<SalesmanBusinessDataVO.BusinessTypeStatisticsVO> statistics) {
        return statistics.stream().filter(item -> !BUSINESS_TYPE_CUSTOMER_REFERRAL.equals(item.getBusinessType()))
            .map(SalesmanBusinessDataVO.BusinessTypeStatisticsVO::getTransactionAmountCents)
            .mapToLong(amount -> amount == null ? 0L : amount).sum();
    }

    private long sumTransactionOrderCounts(List<SalesmanBusinessDataVO.BusinessTypeStatisticsVO> statistics) {
        return statistics.stream().filter(item -> !BUSINESS_TYPE_CUSTOMER_REFERRAL.equals(item.getBusinessType()))
            .map(SalesmanBusinessDataVO.BusinessTypeStatisticsVO::getTransactionOrderCount)
            .mapToLong(count -> count == null ? 0L : count).sum();
    }

    private long sumCommissionAmounts(List<SalesmanBusinessDataVO.BusinessTypeStatisticsVO> statistics) {
        return statistics.stream().map(SalesmanBusinessDataVO.BusinessTypeStatisticsVO::getCommissionAmountCents)
            .mapToLong(amount -> amount == null ? 0L : amount).sum();
    }

    private long zeroIfNull(Long amount) {
        return amount == null ? 0L : amount;
    }

    private String normalizeBusinessType(String businessType) {
        if (businessType == null || businessType.isBlank()) {
            return null;
        }
        String normalizedBusinessType = businessType.trim().toLowerCase(Locale.ROOT);
        return switch (normalizedBusinessType) {
            case BUSINESS_TYPE_CAR_SALE, BUSINESS_TYPE_INSURANCE, BUSINESS_TYPE_ACCESSORY_SALE, BUSINESS_TYPE_CUSTOMER_REFERRAL,
                BUSINESS_TYPE_CHARGING, BUSINESS_TYPE_AFTER_SALE -> normalizedBusinessType;
            default -> throw new ServiceException("不支持的业务类型筛选条件");
        };
    }

    private String normalizeLedgerStatus(String ledgerStatus) {
        if (ledgerStatus == null || ledgerStatus.isBlank()) {
            return null;
        }
        return switch (ledgerStatus) {
            case "pending", "available", "settling", "settled", "withdrawing", "withdrawn" -> ledgerStatus;
            default -> throw new ServiceException("不支持的收益状态筛选条件");
        };
    }

    private QueryWindow queryWindow(SalesmanBusinessDataQueryDTO queryDTO) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = queryDTO.getStartDate() == null ? today : queryDTO.getStartDate();
        LocalDate endDate = queryDTO.getEndDate() == null ? today : queryDTO.getEndDate();
        return new QueryWindow(startDate, endDate, startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay());
    }

    private QueryWindow detailQueryWindow(SalesmanBusinessDataQueryDTO queryDTO) {
        if (queryDTO.getStartDate() != null && queryDTO.getEndDate() != null) {
            return queryWindow(queryDTO);
        }
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusYears(1);
        return new QueryWindow(startDate, today, startDate.atStartOfDay(), today.plusDays(1).atStartOfDay());
    }

    private static class QueryWindow {
        private final LocalDate startDate;
        private final LocalDate endDate;
        private final LocalDateTime startTime;
        private final LocalDateTime endTimeExclusive;

        private QueryWindow(LocalDate startDate, LocalDate endDate, LocalDateTime startTime, LocalDateTime endTimeExclusive) {
            this.startDate = startDate;
            this.endDate = endDate;
            this.startTime = startTime;
            this.endTimeExclusive = endTimeExclusive;
        }
    }
}
