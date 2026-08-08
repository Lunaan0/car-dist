package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppFinanceDetailQueryDTO;
import com.ruoyi.backend.entity.dto.AppFinanceTrendQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.dto.SalesmanWithdrawalCreateDTO;
import com.ruoyi.backend.entity.vo.AppFinanceLedgerVO;
import com.ruoyi.backend.entity.vo.SalesmanWithdrawalOverviewVO;
import com.ruoyi.backend.entity.vo.SalesmanWithdrawalResultVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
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
public class AppFinanceService {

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

    private static final Set<String> PENDING_STATUSES = Set.of(STATUS_PENDING, STATUS_SETTLING);
    private static final Set<String> SETTLED_STATUSES = Set.of(STATUS_SETTLED, STATUS_WITHDRAWING, STATUS_WITHDRAWN);

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistUserBankCardService bankCardService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistFinanceCenterService financeCenterService;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;

    public List<AppFinanceLedgerVO> getCore(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(storeId)
            .orderByDesc(DistFinanceLedger::getOccurredTime)
            .orderByDesc(DistFinanceLedger::getId);
        return toAppLedgerVos(ledgerMapper.selectList(wrapper));
    }

    public List<AppFinanceLedgerVO> getTrend(Long managerUserId, AppFinanceTrendQueryDTO queryDTO) {
        Long storeId = resolveStoreId(managerUserId);
        TrendWindow trendWindow = resolveTrendWindow(queryDTO);

        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(storeId)
            .ge(DistFinanceLedger::getOccurredTime, trendWindow.startTime())
            .lt(DistFinanceLedger::getOccurredTime, trendWindow.endTimeExclusive())
            .orderByAsc(DistFinanceLedger::getOccurredTime)
            .orderByAsc(DistFinanceLedger::getId);
        return toAppLedgerVos(ledgerMapper.selectList(wrapper));
    }

    public List<AppFinanceLedgerVO> getRecentIncome(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LocalDateTime recentStart = LocalDate.now().minusDays(6).atStartOfDay();
        LocalDateTime nowExclusive = LocalDateTime.now().plusNanos(1);

        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(storeId)
            .ge(DistFinanceLedger::getOccurredTime, recentStart)
            .lt(DistFinanceLedger::getOccurredTime, nowExclusive)
            .gt(DistFinanceLedger::getAmountCents, 0L)
            .orderByDesc(DistFinanceLedger::getOccurredTime)
            .orderByDesc(DistFinanceLedger::getId);
        return toAppLedgerVos(ledgerMapper.selectList(wrapper));
    }

    public List<AppFinanceLedgerVO> getDetail(Long managerUserId, AppFinanceDetailQueryDTO queryDTO) {
        return toAppLedgerVos(listDetailLedgers(managerUserId, queryDTO));
    }

    /**
     * 导出在服务端生成，仍可使用持久化实体中的 Excel 注解；JSON 接口则必须走白名单 VO。
     */
    public List<DistFinanceLedger> listDetailExport(Long managerUserId, AppFinanceDetailQueryDTO queryDTO) {
        return listDetailLedgers(managerUserId, queryDTO);
    }

    public SalesmanWithdrawalOverviewVO getWithdrawalOverview(Long managerUserId) {
        DistUser manager = requireStoreManager(managerUserId);
        List<DistFinanceLedger> ledgers = listWithdrawableLedgers(manager.getId(), manager.getStoreId());
        long availableAmount = ledgers.stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value)
            .sum();
        long pendingCount = withdrawalMapper.selectCount(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, manager.getId())
            .in(DistFinanceWithdrawal::getAuditStatus, "pending", "approved"));
        var config = deliveryRuleConfigService.getConfig();
        Long threshold = config == null ? 0L : config.getWithdrawThresholdCents();
        return SalesmanWithdrawalOverviewVO.builder()
            .availableAmountCents(availableAmount)
            .withdrawThresholdCents(threshold == null ? 0L : threshold)
            .bankCard(bankCardService.getCurrentBankCard(manager.getId()))
            .hasPendingWithdrawal(pendingCount > 0)
            .estimatedArrivalText("1-3个工作日到账")
            .build();
    }

    public SalesmanWithdrawalResultVO createWithdrawal(Long managerUserId, SalesmanWithdrawalCreateDTO request) {
        DistUser manager = requireStoreManager(managerUserId);
        if (bankCardService.getCurrentBankCardEntity(manager.getId()) == null) {
            throw new ServiceException("请先绑定提现银行卡");
        }
        List<DistFinanceLedger> ledgers = listWithdrawableLedgers(manager.getId(), manager.getStoreId());
        if (ledgers.isEmpty()) {
            throw new ServiceException("当前没有可提现收益");
        }
        long availableAmount = ledgers.stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value)
            .sum();
        if (request.getApplyAmountCents() == null || request.getApplyAmountCents() != availableAmount) {
            throw new ServiceException("提现金额必须等于当前全部可提现金额");
        }
        FinanceWithdrawalCreateDTO dto = new FinanceWithdrawalCreateDTO();
        dto.setApplicantUserId(manager.getId());
        dto.setApplyAmountCents(availableAmount);
        dto.setLedgerIds(ledgers.stream().map(DistFinanceLedger::getId).toList());
        dto.setRemark("门店端提现申请");
        Long withdrawalId = financeCenterService.createWithdrawal(dto);
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(withdrawalId);
        return SalesmanWithdrawalResultVO.builder()
            .id(withdrawal.getId())
            .withdrawalNo(withdrawal.getWithdrawalNo())
            .applyAmountCents(withdrawal.getApplyAmountCents())
            .auditStatus(withdrawal.getAuditStatus())
            .build();
    }

    private List<DistFinanceLedger> listDetailLedgers(Long managerUserId, AppFinanceDetailQueryDTO queryDTO) {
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

    private List<AppFinanceLedgerVO> toAppLedgerVos(List<DistFinanceLedger> ledgers) {
        return ledgers.stream().map(ledger -> AppFinanceLedgerVO.builder()
            .id(ledger.getId())
            .ledgerNo(ledger.getLedgerNo())
            .ledgerType(ledger.getLedgerType())
            .businessType(ledger.getBusinessType())
            .sourceType(ledger.getSourceType())
            .sourceNo(ledger.getSourceNo())
            .beneficiaryName(ledger.getBeneficiaryName())
            .amountCents(ledger.getAmountCents())
            .ledgerStatus(ledger.getLedgerStatus())
            .occurredTime(ledger.getOccurredTime())
            .availableTime(ledger.getAvailableTime())
            .build()).toList();
    }

    private LambdaQueryWrapper<DistFinanceLedger> baseStoreWrapper(Long storeId) {
        return new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .ne(DistFinanceLedger::getLedgerStatus, STATUS_REVERSED);
    }

    private List<DistFinanceLedger> listWithdrawableLedgers(Long managerUserId, Long storeId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .eq(DistFinanceLedger::getBeneficiaryUserId, managerUserId)
            .in(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION, LEDGER_TYPE_DELIVERY)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
            .isNull(DistFinanceLedger::getWithdrawalId)
            .orderByAsc(DistFinanceLedger::getId));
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

    private DistUser requireStoreManager(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null) {
            throw new ServiceException("当前账号不是已绑定门店的店长");
        }
        DistStore store = distStoreService.getById(manager.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        return manager;
    }

    private TrendWindow resolveTrendWindow(AppFinanceTrendQueryDTO queryDTO) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = queryDTO == null || queryDTO.getStartDate() == null
            ? today.withDayOfMonth(1)
            : queryDTO.getStartDate();
        LocalDate endDate = queryDTO == null || queryDTO.getEndDate() == null
            ? today
            : queryDTO.getEndDate();
        if (startDate.isAfter(today)) {
            throw new ServiceException("趋势开始日期不能晚于今天");
        }
        LocalDateTime startTime = startDate.atStartOfDay();
        LocalDateTime endTimeExclusive = capAtNowExclusive(endDate.plusDays(1).atStartOfDay());
        return new TrendWindow(startTime, endTimeExclusive);
    }

    private record MonthWindow(LocalDateTime startTime, LocalDateTime endTimeExclusive) {
    }

    private record TrendWindow(LocalDateTime startTime, LocalDateTime endTimeExclusive) {
    }
}
