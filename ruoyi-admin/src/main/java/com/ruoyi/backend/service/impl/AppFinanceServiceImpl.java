package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppFinanceDetailQueryDTO;
import com.ruoyi.backend.entity.vo.AppFinanceDetailExportVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.service.AppFinanceService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Set;

/**
 * 门店端财务中心原始台账查询服务。
 *
 * <p>前端页面仍然保留“核心数据 / 趋势 / 近期收益 / 收益明细”四个入口，但后端返回值统一为
 * {@code dist_finance_ledger} 表中的原始记录，只负责门店身份校验和必要的查询条件过滤，
 * 不再在服务层做聚合、展示文案映射或结构重组。</p>
 */
@Service
@RequiredArgsConstructor
public class AppFinanceServiceImpl implements AppFinanceService {

    private static final String STATUS_REVERSED = "reversed";
    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_SETTLING = "settling";
    private static final String STATUS_SETTLED = "settled";
    private static final String STATUS_WITHDRAWING = "withdrawing";
    private static final String STATUS_WITHDRAWN = "withdrawn";

    private static final String LEDGER_TYPE_COMMISSION = "commission";
    private static final String LEDGER_TYPE_DELIVERY = "delivery_service_fee";

    private static final String DETAIL_TAB_INCOME = "income";
    private static final String DETAIL_TAB_EXPENSE = "expense";
    private static final String DETAIL_TAB_SETTLED = "settled";
    private static final String DETAIL_TAB_PENDING = "pending";

    private static final String DETAIL_TYPE_ALL = "all";
    private static final String DETAIL_TYPE_ORDER = "order";
    private static final String DETAIL_TYPE_COMMISSION = "commission";
    private static final String DETAIL_TYPE_OTHER = "other";

    private static final String DETAIL_MONTH_CURRENT = "current";
    private static final String DETAIL_MONTH_LAST = "last";
    private static final String DETAIL_MONTH_THREE = "3months";

    private static final Set<String> PENDING_STATUSES = Set.of(STATUS_PENDING, STATUS_AVAILABLE, STATUS_SETTLING);
    private static final Set<String> SETTLED_STATUSES = Set.of(STATUS_SETTLED, STATUS_WITHDRAWING, STATUS_WITHDRAWN);

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final DistFinanceLedgerMapper ledgerMapper;

    @Override
    public List<DistFinanceLedger> getCore(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(storeId)
            .orderByDesc(DistFinanceLedger::getOccurredTime)
            .orderByDesc(DistFinanceLedger::getId);
        return ledgerMapper.selectList(wrapper);
    }

    @Override
    public List<DistFinanceLedger> getTrend(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        LocalDateTime monthEndExclusive = capAtNowExclusive(monthStart.plusMonths(1));

        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(storeId)
            .ge(DistFinanceLedger::getOccurredTime, monthStart)
            .lt(DistFinanceLedger::getOccurredTime, monthEndExclusive)
            .orderByAsc(DistFinanceLedger::getOccurredTime)
            .orderByAsc(DistFinanceLedger::getId);
        return ledgerMapper.selectList(wrapper);
    }

    @Override
    public List<DistFinanceLedger> getRecentIncome(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LocalDateTime recentStart = LocalDate.now().minusDays(6).atStartOfDay();
        LocalDateTime nowExclusive = LocalDateTime.now().plusNanos(1);

        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(storeId)
            .ge(DistFinanceLedger::getOccurredTime, recentStart)
            .lt(DistFinanceLedger::getOccurredTime, nowExclusive)
            .gt(DistFinanceLedger::getAmountCents, 0L)
            .orderByDesc(DistFinanceLedger::getOccurredTime)
            .orderByDesc(DistFinanceLedger::getId);
        return ledgerMapper.selectList(wrapper);
    }

    @Override
    public List<DistFinanceLedger> getDetail(Long managerUserId, AppFinanceDetailQueryDTO queryDTO) {
        Long storeId = resolveStoreId(managerUserId);
        String detailTab = normalizeDetailTab(queryDTO == null ? null : queryDTO.getTab());
        String detailType = normalizeDetailType(queryDTO == null ? null : queryDTO.getType());
        MonthWindow monthWindow = resolveMonthWindow(queryDTO == null ? null : queryDTO.getMonth());

        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(storeId)
            .ge(DistFinanceLedger::getOccurredTime, monthWindow.startTime())
            .lt(DistFinanceLedger::getOccurredTime, monthWindow.endTimeExclusive());

        applyDetailTabFilter(wrapper, detailTab);
        applyDetailTypeFilter(wrapper, detailType);

        wrapper
            .orderByDesc(DistFinanceLedger::getOccurredTime)
            .orderByDesc(DistFinanceLedger::getId);
        return ledgerMapper.selectList(wrapper);
    }

    @Override
    public List<DistFinanceLedger> listDetailExport(Long managerUserId, AppFinanceDetailQueryDTO queryDTO) {
        // 导出直接复用原始台账查询，金额、状态和类型均不做任何展示层转换。
        return getDetail(managerUserId, queryDTO);
    }

    private AppFinanceDetailExportVO toDetailExportVO(DistFinanceLedger ledger) {
        AppFinanceDetailExportVO exportVO = new AppFinanceDetailExportVO();
        exportVO.setOccurredTime(ledger.getOccurredTime());
        exportVO.setLedgerTypeName(resolveLedgerTypeName(ledger.getLedgerType(), ledger.getAmountCents()));
        exportVO.setSourceNo(ledger.getSourceNo());
        exportVO.setLedgerNo(ledger.getLedgerNo());
        // 台账以分存储；报表按元导出并固定两位小数，避免消费者自行换算时出现精度差异。
        exportVO.setAmount(BigDecimal.valueOf(ledger.getAmountCents() == null ? 0L : ledger.getAmountCents())
            .movePointLeft(2)
            .setScale(2, RoundingMode.UNNECESSARY));
        exportVO.setLedgerStatusName(resolveLedgerStatusName(ledger.getLedgerStatus()));
        return exportVO;
    }

    private String resolveLedgerTypeName(String ledgerType, Long amountCents) {
        if (LEDGER_TYPE_DELIVERY.equals(ledgerType)) {
            return "订单收入";
        }
        if (LEDGER_TYPE_COMMISSION.equals(ledgerType)) {
            return "佣金收入";
        }
        return amountCents != null && amountCents < 0 ? "其他支出" : "其他收入";
    }

    private String resolveLedgerStatusName(String ledgerStatus) {
        if (STATUS_PENDING.equals(ledgerStatus)) {
            return "待结算";
        }
        if (STATUS_AVAILABLE.equals(ledgerStatus)) {
            return "可提现";
        }
        if (STATUS_SETTLING.equals(ledgerStatus)) {
            return "结算中";
        }
        if (STATUS_SETTLED.equals(ledgerStatus)) {
            return "已结算";
        }
        if (STATUS_WITHDRAWING.equals(ledgerStatus)) {
            return "提现中";
        }
        if (STATUS_WITHDRAWN.equals(ledgerStatus)) {
            return "已提现";
        }
        return STATUS_REVERSED.equals(ledgerStatus) ? "已冲正" : ledgerStatus;
    }

    private LambdaQueryWrapper<DistFinanceLedger> baseStoreWrapper(Long storeId) {
        return new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .ne(DistFinanceLedger::getLedgerStatus, STATUS_REVERSED);
    }

    private void applyDetailTabFilter(LambdaQueryWrapper<DistFinanceLedger> wrapper, String detailTab) {
        switch (detailTab) {
            case DETAIL_TAB_INCOME -> wrapper.gt(DistFinanceLedger::getAmountCents, 0L);
            case DETAIL_TAB_EXPENSE -> wrapper.lt(DistFinanceLedger::getAmountCents, 0L);
            case DETAIL_TAB_SETTLED -> wrapper.in(DistFinanceLedger::getLedgerStatus, SETTLED_STATUSES);
            case DETAIL_TAB_PENDING -> wrapper.in(DistFinanceLedger::getLedgerStatus, PENDING_STATUSES);
            default -> {
            }
        }
    }

    private void applyDetailTypeFilter(LambdaQueryWrapper<DistFinanceLedger> wrapper, String detailType) {
        switch (detailType) {
            case DETAIL_TYPE_ORDER -> wrapper.eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_DELIVERY);
            case DETAIL_TYPE_COMMISSION -> wrapper.eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION);
            case DETAIL_TYPE_OTHER -> wrapper.and(item -> item
                .notIn(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION, LEDGER_TYPE_DELIVERY)
                .or()
                .isNull(DistFinanceLedger::getLedgerType));
            default -> {
                // all 不追加类型过滤
            }
        }
    }

    private String normalizeDetailTab(String detailTab) {
        if (detailTab == null || detailTab.isBlank()) {
            return DETAIL_TAB_INCOME;
        }
        return switch (detailTab) {
            case DETAIL_TAB_INCOME, DETAIL_TAB_EXPENSE, DETAIL_TAB_SETTLED, DETAIL_TAB_PENDING -> detailTab;
            default -> throw new ServiceException("不支持的收益明细 Tab 筛选条件");
        };
    }

    private String normalizeDetailType(String detailType) {
        if (detailType == null || detailType.isBlank()) {
            return DETAIL_TYPE_ALL;
        }
        return switch (detailType) {
            case DETAIL_TYPE_ALL, DETAIL_TYPE_ORDER, DETAIL_TYPE_COMMISSION, DETAIL_TYPE_OTHER -> detailType;
            default -> throw new ServiceException("不支持的收益类型筛选条件");
        };
    }

    private MonthWindow resolveMonthWindow(String monthScope) {
        LocalDate currentMonthStart = LocalDate.now().withDayOfMonth(1);
        LocalDateTime nowExclusive = LocalDateTime.now().plusNanos(1);
        String normalizedScope = monthScope == null || monthScope.isBlank() ? DETAIL_MONTH_CURRENT : monthScope;

        return switch (normalizedScope) {
            case DETAIL_MONTH_CURRENT -> new MonthWindow(
                currentMonthStart.atStartOfDay(),
                capAtNowExclusive(currentMonthStart.plusMonths(1).atStartOfDay(), nowExclusive)
            );
            case DETAIL_MONTH_LAST -> new MonthWindow(
                currentMonthStart.minusMonths(1).atStartOfDay(),
                currentMonthStart.atStartOfDay()
            );
            case DETAIL_MONTH_THREE -> new MonthWindow(
                currentMonthStart.minusMonths(2).atStartOfDay(),
                capAtNowExclusive(currentMonthStart.plusMonths(1).atStartOfDay(), nowExclusive)
            );
            default -> throw new ServiceException("不支持的月份范围筛选条件");
        };
    }

    /**
     * 以“当前时刻”为上界截断当前月相关查询，避免未来脏数据提前进入趋势图、近期收益和近三个月明细。
     */
    private LocalDateTime capAtNowExclusive(LocalDateTime upperBoundExclusive) {
        return capAtNowExclusive(upperBoundExclusive, LocalDateTime.now().plusNanos(1));
    }

    private LocalDateTime capAtNowExclusive(LocalDateTime upperBoundExclusive, LocalDateTime nowExclusive) {
        return upperBoundExclusive.isBefore(nowExclusive) ? upperBoundExclusive : nowExclusive;
    }

    /**
     * 从店长账号解析所属门店 ID，避免跨门店读取台账。
     */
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

    private record MonthWindow(LocalDateTime startTime, LocalDateTime endTimeExclusive) {
    }
}
