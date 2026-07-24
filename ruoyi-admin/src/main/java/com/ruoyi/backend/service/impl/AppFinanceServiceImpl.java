package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppFinanceCoreVO;
import com.ruoyi.backend.entity.vo.AppFinanceRecentIncomeVO;
import com.ruoyi.backend.entity.vo.AppFinanceTrendVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.service.AppFinanceService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 门店端财务中心数据服务实现。
 *
 * <p>所有查询均从当前店长账号解析所属门店，后续台账查询使用该门店 ID 过滤。
 * 金额统一使用分返回，客户端负责格式化展示。</p>
 */
@Service
@RequiredArgsConstructor
public class AppFinanceServiceImpl implements AppFinanceService {

    private static final ZoneId ZONE_ID = ZoneId.systemDefault();
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("MM-dd");
    private static final DateTimeFormatter WEEKDAY_FORMATTER = DateTimeFormatter.ofPattern("MM-dd EEEE");
    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_SETTLING = "settling";
    private static final String STATUS_SETTLED = "settled";
    private static final String STATUS_WITHDRAWING = "withdrawing";
    private static final String STATUS_WITHDRAWN = "withdrawn";
    private static final String LEDGER_TYPE_COMMISSION = "commission";
    private static final String LEDGER_TYPE_DELIVERY = "delivery_service_fee";

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final DistFinanceLedgerMapper ledgerMapper;

    /**
     * 查询门店财务核心数据。
     *
     * <p>门店总收益 = 所有未冲正台账累计；本月佣金 = 本月入账台账累计；
     * 待结算 = pending/available/settling 状态累计；已结算 = settled/withdrawing/withdrawn 状态累计。</p>
     */
    @Override
    public AppFinanceCoreVO getCore(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);

        // 查询门店所有未冲正的台账
        List<DistFinanceLedger> allLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .ne(DistFinanceLedger::getLedgerStatus, "reversed"));

        // 门店总收益：所有未冲正台账累计
        long totalIncomeCents = sumAmount(allLedgers);

        // 本月佣金：本月入账的台账累计
        LocalDate today = LocalDate.now();
        LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();
        Date monthStartDate = Date.from(monthStart.atZone(ZONE_ID).toInstant());
        List<DistFinanceLedger> monthLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .ne(DistFinanceLedger::getLedgerStatus, "reversed")
            .ge(DistFinanceLedger::getOccurredTime, monthStart));
        long monthlyCommissionCents = sumAmount(monthLedgers);

        // 待结算金额：pending / available / settling 状态
        long pendingSettlementCents = allLedgers.stream()
            .filter(ledger -> STATUS_PENDING.equals(ledger.getLedgerStatus())
                || STATUS_AVAILABLE.equals(ledger.getLedgerStatus())
                || STATUS_SETTLING.equals(ledger.getLedgerStatus()))
            .mapToLong(ledger -> ledger.getAmountCents() == null ? 0L : ledger.getAmountCents())
            .sum();

        // 已结算金额：settled / withdrawing / withdrawn 状态
        long settledCents = allLedgers.stream()
            .filter(ledger -> STATUS_SETTLED.equals(ledger.getLedgerStatus())
                || STATUS_WITHDRAWING.equals(ledger.getLedgerStatus())
                || STATUS_WITHDRAWN.equals(ledger.getLedgerStatus()))
            .mapToLong(ledger -> ledger.getAmountCents() == null ? 0L : ledger.getAmountCents())
            .sum();

        return AppFinanceCoreVO.builder()
            .totalIncomeCents(totalIncomeCents)
            .monthlyCommissionCents(monthlyCommissionCents)
            .pendingSettlementCents(pendingSettlementCents)
            .settledCents(settledCents)
            .build();
    }

    /**
     * 查询门店本月收益趋势（按日）。
     *
     * <p>以本月1号到今天为范围，按日分组统计每天的收益金额。
     * 即使某天没有收益也会返回该天的数据点（金额为0），保证折线图连续。</p>
     */
    @Override
    public AppFinanceTrendVO getTrend(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDateTime monthStartTime = monthStart.atStartOfDay();

        List<DistFinanceLedger> monthLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .ne(DistFinanceLedger::getLedgerStatus, "reversed")
            .ge(DistFinanceLedger::getOccurredTime, monthStartTime));

        // 按日分组统计
        Map<LocalDate, Long> dailyAmounts = monthLedgers.stream()
            .filter(ledger -> ledger.getOccurredTime() != null)
            .collect(Collectors.groupingBy(
                ledger -> ledger.getOccurredTime().atZone(ZONE_ID).toLocalDate(),
                Collectors.summingLong(ledger -> ledger.getAmountCents() == null ? 0L : ledger.getAmountCents())
            ));

        // 构建从本月1号到今天的完整日期序列，确保折线图连续
        List<AppFinanceTrendVO.TrendItem> items = new ArrayList<>();
        for (LocalDate date = monthStart; !date.isAfter(today); date = date.plusDays(1)) {
            items.add(AppFinanceTrendVO.TrendItem.builder()
                .date(date.format(DATE_FORMATTER))
                .amountCents(dailyAmounts.getOrDefault(date, 0L))
                .build());
        }

        return AppFinanceTrendVO.builder().items(items).build();
    }

    /**
     * 查询门店近期收益概览列表。
     *
     * <p>按日期和收益类型（订单收入/佣金收入）分组，展示最近几天的收益汇总。
     * 日期文本使用相对表达（今天/昨天）或绝对日期+星期，按日期降序排列。</p>
     */
    @Override
    public AppFinanceRecentIncomeVO getRecentIncome(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LocalDate today = LocalDate.now();
        // 取最近7天的数据
        LocalDateTime recentStart = today.minusDays(6).atStartOfDay();

        List<DistFinanceLedger> recentLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .ne(DistFinanceLedger::getLedgerStatus, "reversed")
            .ge(DistFinanceLedger::getOccurredTime, recentStart));

        if (recentLedgers.isEmpty()) {
            return AppFinanceRecentIncomeVO.builder().items(Collections.emptyList()).build();
        }

        // 按日期 + 收益类型分组统计
        // 使用 LinkedHashMap 保持插入顺序，后续再按日期降序排列
        Map<String, Map<String, Long>> groupedAmounts = new LinkedHashMap<>();
        for (DistFinanceLedger ledger : recentLedgers) {
            if (ledger.getOccurredTime() == null) {
                continue;
            }
            LocalDate date = ledger.getOccurredTime().atZone(ZONE_ID).toLocalDate();
            String dateKey = date.format(DateTimeFormatter.ISO_LOCAL_DATE);
            String typeLabel = resolveIncomeTypeLabel(ledger.getLedgerType());

            groupedAmounts.computeIfAbsent(dateKey, k -> new LinkedHashMap<>())
                .merge(typeLabel, ledger.getAmountCents() == null ? 0L : ledger.getAmountCents(), Long::sum);
        }

        // 构建返回结果，按日期降序排列
        List<AppFinanceRecentIncomeVO.RecentIncomeItem> items = new ArrayList<>();
        List<String> sortedDateKeys = groupedAmounts.keySet().stream()
            .sorted(Collections.reverseOrder())
            .collect(Collectors.toList());

        for (String dateKey : sortedDateKeys) {
            LocalDate date = LocalDate.parse(dateKey);
            String dateText = buildDateText(date, today);
            Map<String, Long> typeAmounts = groupedAmounts.get(dateKey);

            // 每个日期下按类型输出，佣金收入在前，订单收入在后
            for (Map.Entry<String, Long> entry : typeAmounts.entrySet()) {
                items.add(AppFinanceRecentIncomeVO.RecentIncomeItem.builder()
                    .dateText(dateText)
                    .incomeTypeLabel(entry.getKey())
                    .amountCents(entry.getValue())
                    .build());
            }
        }

        return AppFinanceRecentIncomeVO.builder().items(items).build();
    }

    /** 根据台账类型解析收益类型标签 */
    private String resolveIncomeTypeLabel(String ledgerType) {
        if (LEDGER_TYPE_DELIVERY.equals(ledgerType)) {
            return "订单收入";
        }
        if (LEDGER_TYPE_COMMISSION.equals(ledgerType)) {
            return "佣金收入";
        }
        return "其他收入";
    }

    /** 构建日期显示文本：今天/昨天用相对表达，其余用 MM-dd 星期 */
    private String buildDateText(LocalDate date, LocalDate today) {
        if (date.equals(today)) {
            return "今天";
        }
        if (date.equals(today.minusDays(1))) {
            return "昨天";
        }
        String weekday = date.getDayOfWeek().toString();
        String weekdayCn = switch (weekday) {
            case "MONDAY" -> "星期一";
            case "TUESDAY" -> "星期二";
            case "WEDNESDAY" -> "星期三";
            case "THURSDAY" -> "星期四";
            case "FRIDAY" -> "星期五";
            case "SATURDAY" -> "星期六";
            case "SUNDAY" -> "星期日";
            default -> "";
        };
        return date.format(DATE_FORMATTER) + " " + weekdayCn;
    }

    private long sumAmount(List<DistFinanceLedger> ledgers) {
        return ledgers.stream()
            .mapToLong(ledger -> ledger.getAmountCents() == null ? 0L : ledger.getAmountCents())
            .sum();
    }

    /** 从店长账号解析所属门店ID，校验账号角色和门店状态 */
    private Long resolveStoreId(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null) {
            throw new ServiceException("当前账号不是已绑定门店的店长");
        }
        DistStore store = distStoreService.getById(manager.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        return store.getId();
    }
}
