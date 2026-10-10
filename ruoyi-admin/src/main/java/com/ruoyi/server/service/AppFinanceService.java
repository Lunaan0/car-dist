package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.server.entity.domain.DistIncomeAllocation;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistFinanceSettlement;
import com.ruoyi.server.entity.domain.DistFinanceSettlementTaxItem;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistStoreRevenueSnapshot;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.AppFinanceDetailQueryDTO;
import com.ruoyi.server.entity.dto.AppFinanceTrendQueryDTO;
import com.ruoyi.server.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.server.entity.vo.AppFinanceLedgerVO;
import com.ruoyi.server.entity.vo.AppFinanceDetailPageVO;
import com.ruoyi.server.entity.vo.AppFinanceCoreVO;
import com.ruoyi.server.entity.vo.AppFinanceDetailExportVO;
import com.ruoyi.server.entity.vo.AppFinanceWithdrawalHistoryPageVO;
import com.ruoyi.server.entity.vo.AppFinanceWithdrawalHistorySummaryVO;
import com.ruoyi.server.entity.vo.FinanceWithdrawalVO;
import com.ruoyi.server.entity.vo.SalesmanWithdrawalOverviewVO;
import com.ruoyi.server.entity.vo.SalesmanWithdrawalResultVO;
import com.ruoyi.server.entity.vo.StoreRevenueTrendVO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistFinanceSettlementMapper;
import com.ruoyi.server.mapper.DistFinanceSettlementTaxItemMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.server.mapper.DistIncomeAllocationMapper;
import com.ruoyi.server.mapper.DistReferralIncomeDetailMapper;
import com.ruoyi.server.mapper.DistStoreRevenueDailySnapshotMapper;
import com.ruoyi.server.mapper.DistStoreRevenueSnapshotMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 门店端财务中心原始台账查询服务。
 *
 * <p>核心数据入口返回受益人范围内的金额汇总；趋势和收益明细入口返回
 * {@code dist_finance_ledger} 表中的原始记录，近期收益还会合并尚未生成台账的订单收益归属。
 * 服务层统一负责门店身份校验、受益人范围限制和与财务状态一致的统计口径；结算税额、税后生效金额
 * 和推荐门店来源也在此投影，保证首页、明细、汇总和导出使用同一口径。</p>
 */
@Service
public class AppFinanceService {

    private static final String STATUS_REVERSED = "reversed";
    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_ELIGIBLE = "eligible";
    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_SETTLING = "settling";
    private static final String STATUS_SETTLED = "settled";
    private static final String STATUS_WITHDRAWING = "withdrawing";
    private static final String STATUS_WITHDRAWN = "withdrawn";

    private static final String LEDGER_TYPE_COMMISSION = "commission";
    private static final String LEDGER_TYPE_DELIVERY = "delivery_service_fee";
    /**
     * 结算付款时生成的负向代扣税台账属于费用，不是佣金收入。
     * 它仍保留在财务明细和提现净额计算中，但不能降低工作台的佣金收益指标。
     */
    private static final String SOURCE_SETTLEMENT_TAX = "settlement_tax";

    private static final String DETAIL_TAB_INCOME = "income";
    private static final String DETAIL_TAB_EXPENSE = "expense";
    private static final String DETAIL_TAB_SETTLED = "settled";
    private static final String DETAIL_TAB_PENDING = "pending";

    private static final String DETAIL_TYPE_ALL = "all";
    private static final String DETAIL_TYPE_ORDER = "order";
    private static final String DETAIL_TYPE_COMMISSION = "commission";
    private static final String DETAIL_TYPE_REFERRAL = "referral";
    private static final String DETAIL_TYPE_OTHER = "other";

    private static final String DETAIL_MONTH_CURRENT = "current";
    private static final String DETAIL_MONTH_LAST = "last";
    private static final String DETAIL_MONTH_THREE = "3months";

    private static final Set<String> FROZEN_STATUSES = Set.of(STATUS_PENDING);
    private static final Set<String> PENDING_FINANCE_STATUSES = Set.of(STATUS_AVAILABLE, STATUS_SETTLING);
    private static final Set<String> PENDING_DETAIL_STATUSES = Set.of(STATUS_PENDING, STATUS_AVAILABLE, STATUS_SETTLING);
    private static final Set<String> SETTLED_STATUSES = Set.of(STATUS_SETTLED, STATUS_WITHDRAWING, STATUS_WITHDRAWN);
    /**
     * 门店端提现与财务中心的冻结校验必须使用同一状态口径。
     * available 表示收益已可进入结算流程，只有 settled 表示结算完成并允许创建提现申请。
     */
    private static final Set<String> WITHDRAWABLE_STATUSES = Set.of(STATUS_SETTLED);
    /** 工作台周期佣金只接受明确的现金台账生命周期状态，历史脏状态不能混入统计金额。 */
    private static final Set<String> COMMISSION_STATUSES = Set.of(
        STATUS_PENDING, STATUS_SETTLING, STATUS_AVAILABLE, STATUS_SETTLED, STATUS_WITHDRAWING, STATUS_WITHDRAWN);
    private static final Set<String> ORDER_ALLOCATION_ROLE_LEVELS = Set.of("salesman", "store", "manager");
    private static final Set<String> UNLEDGERED_ALLOCATION_STATUSES = Set.of(STATUS_PENDING, STATUS_ELIGIBLE);

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistUserBankCardService bankCardService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistFinanceCenterService financeCenterService;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistFinanceSettlementMapper settlementMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final DistIncomeAllocationMapper incomeAllocationMapper;
    private final DistStoreRevenueSnapshotMapper revenueSnapshotMapper;
    private final DistStoreRevenueDailySnapshotMapper revenueDailySnapshotMapper;
    /** 逐笔核税当前值为可选依赖，未部署核税明细表时兼容旧的结算单级分摊逻辑。 */
    @Autowired(required = false)
    private DistFinanceSettlementTaxItemMapper settlementTaxItemMapper;
    /** 推荐奖励来源为可选投影依赖，兼容历史单测和不启用推荐模块的部署。 */
    @Autowired(required = false)
    private DistReferralIncomeDetailMapper referralIncomeDetailMapper;
    @Autowired(required = false)
    private ICarOrderService carOrderService;
    @Autowired(required = false)
    private IDistReferralRecordService referralRecordService;
    @Autowired
    private FullWithdrawalRequestService fullWithdrawalRequests;
    @org.springframework.beans.factory.annotation.Autowired private MoneyPayoutHistoryService payoutHistory;

    @Autowired
    public AppFinanceService(IDistUserService distUserService,
                             IDistStoreService distStoreService,
                             IDistUserBankCardService bankCardService,
                             IDeliveryRuleConfigService deliveryRuleConfigService,
                             IDistFinanceCenterService financeCenterService,
                             DistFinanceLedgerMapper ledgerMapper,
                             DistFinanceSettlementMapper settlementMapper,
                             DistFinanceWithdrawalMapper withdrawalMapper,
                             DistIncomeAllocationMapper incomeAllocationMapper,
                             DistStoreRevenueSnapshotMapper revenueSnapshotMapper,
                             DistStoreRevenueDailySnapshotMapper revenueDailySnapshotMapper) {
        this.distUserService = distUserService;
        this.distStoreService = distStoreService;
        this.bankCardService = bankCardService;
        this.deliveryRuleConfigService = deliveryRuleConfigService;
        this.financeCenterService = financeCenterService;
        this.ledgerMapper = ledgerMapper;
        this.settlementMapper = settlementMapper;
        this.withdrawalMapper = withdrawalMapper;
        this.incomeAllocationMapper = incomeAllocationMapper;
        this.revenueSnapshotMapper = revenueSnapshotMapper;
        this.revenueDailySnapshotMapper = revenueDailySnapshotMapper;
    }

    /**
     * 兼容旧版扩展点和历史单测使用的构造器。
     *
     * <p>推广奖励已从门店统一钱包移除，两个旧依赖仅为保持调用方源码兼容而保留，
     * 不写入成员变量，也不会参与任何门店财务统计或提现校验。</p>
     */
    public AppFinanceService(IDistUserService distUserService,
                             IDistStoreService distStoreService,
                             IDistUserBankCardService bankCardService,
                             IDeliveryRuleConfigService deliveryRuleConfigService,
                             IDistFinanceCenterService financeCenterService,
                             DistFinanceLedgerMapper ledgerMapper,
                             DistFinanceWithdrawalMapper withdrawalMapper,
                             DistIncomeAllocationMapper incomeAllocationMapper,
                             DistReferralIncomeDetailMapper ignoredReferralIncomeDetailMapper,
                             IDistReferralRecordService ignoredReferralRecordService,
                             DistStoreRevenueSnapshotMapper revenueSnapshotMapper,
                             DistStoreRevenueDailySnapshotMapper revenueDailySnapshotMapper) {
        this(distUserService, distStoreService, bankCardService, deliveryRuleConfigService,
            financeCenterService, ledgerMapper, null, withdrawalMapper, incomeAllocationMapper,
            revenueSnapshotMapper, revenueDailySnapshotMapper);
        this.referralIncomeDetailMapper = ignoredReferralIncomeDetailMapper;
        this.referralRecordService = ignoredReferralRecordService;
    }

    /** 兼容未启用结算金额投影的旧版单测/调用方构造器。 */
    public AppFinanceService(IDistUserService distUserService,
                             IDistStoreService distStoreService,
                             IDistUserBankCardService bankCardService,
                             IDeliveryRuleConfigService deliveryRuleConfigService,
                             IDistFinanceCenterService financeCenterService,
                             DistFinanceLedgerMapper ledgerMapper,
                             DistFinanceWithdrawalMapper withdrawalMapper,
                             DistIncomeAllocationMapper incomeAllocationMapper,
                             DistStoreRevenueSnapshotMapper revenueSnapshotMapper,
                             DistStoreRevenueDailySnapshotMapper revenueDailySnapshotMapper) {
        this(distUserService, distStoreService, bankCardService, deliveryRuleConfigService,
            financeCenterService, ledgerMapper, null, withdrawalMapper, incomeAllocationMapper,
            revenueSnapshotMapper, revenueDailySnapshotMapper);
    }

    /**
     * 汇总当前店长名下、未冲正的门店现金台账，作为财务中心顶部四张指标卡片的数据源。
     *
     * <p>定金奖励的 {@code pending} 单独作为冻结展示；{@code available}/{@code settling}
     * 均是等待财务处理的现金，只有 {@code settled} 后才能进入提现余额。</p>
     */
    public AppFinanceCoreVO getCore(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(managerUserId, storeId)
            .orderByDesc(DistFinanceLedger::getOccurredTime)
            .orderByDesc(DistFinanceLedger::getId);
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(wrapper);
        List<AppFinanceLedgerVO> ledgerRecords = toAppLedgerVos(ledgers, false);
        LocalDate currentMonthStart = LocalDate.now().withDayOfMonth(1);
        LocalDateTime currentMonthStartTime = currentMonthStart.atStartOfDay();
        LocalDateTime nextMonthStartTime = currentMonthStart.plusMonths(1).atStartOfDay();

        DistStoreRevenueSnapshot revenueSnapshot = revenueSnapshotMapper.selectById(storeId);
        return AppFinanceCoreVO.builder()
            // 累计实收必须来自订单支付快照，而不是佣金台账：佣金是门店可分配的收入项目，
            // 不能等同于顾客支付的所有订单款项，也不应随提现/结算状态改变。
            .totalIncomeCents(revenueSnapshot == null || revenueSnapshot.getTotalRevenueCents() == null
                ? 0L : revenueSnapshot.getTotalRevenueCents())
            .monthlyCommissionCents(sumEffectiveAmounts(ledgerRecords.stream()
                .filter(record -> LEDGER_TYPE_COMMISSION.equals(record.getLedgerType()))
                .filter(record -> !SOURCE_SETTLEMENT_TAX.equals(record.getSourceType()))
                .filter(record -> isWithin(record.getOccurredTime(), currentMonthStartTime, nextMonthStartTime))
                .toList()))
            .pendingSettlementCents(sumEffectiveAmounts(ledgerRecords.stream()
                .filter(record -> LEDGER_TYPE_COMMISSION.equals(record.getLedgerType()) || LEDGER_TYPE_DELIVERY.equals(record.getLedgerType()))
                // 推广收益使用独立指标展示，不能同时混入门店经营佣金的待处理金额。
                .filter(record -> !SOURCE_SETTLEMENT_TAX.equals(record.getSourceType()))
                .filter(record -> hasLedgerStatus(PENDING_FINANCE_STATUSES, record.getLedgerStatus()))
                .toList()))
            .frozenAmountCents(sumEffectiveAmounts(ledgerRecords.stream()
                .filter(record -> LEDGER_TYPE_COMMISSION.equals(record.getLedgerType()) || LEDGER_TYPE_DELIVERY.equals(record.getLedgerType()))
                .filter(record -> !SOURCE_SETTLEMENT_TAX.equals(record.getSourceType()))
                .filter(record -> hasLedgerStatus(FROZEN_STATUSES, record.getLedgerStatus()))
                .toList()))
            .settledCents(sumEffectiveAmounts(ledgerRecords.stream()
                .filter(record -> LEDGER_TYPE_COMMISSION.equals(record.getLedgerType()) || LEDGER_TYPE_DELIVERY.equals(record.getLedgerType()))
                .filter(record -> !SOURCE_SETTLEMENT_TAX.equals(record.getSourceType()))
                .filter(record -> hasLedgerStatus(SETTLED_STATUSES, record.getLedgerStatus()))
                .toList()))
            .pendingActivationCents(sumPendingActivationCents(storeId, managerUserId))
            .build();
    }

    /**
     * 汇总当前店长在当前门店指定时间周期内的佣金收益。
     *
     * <p>工作台佣金指标必须和顶部的订单统计周期保持一致，而不是查询店长历史全部佣金。
     * 已生成台账的收益按台账发生时间过滤；已生效但尚未生成台账的订单收益归属按
     * {@code eligibleTime} 过滤，缺失时回退到记录创建时间。收益归属仅统计尚未关联台账的记录，
     * 已入账记录由现金台账提供，避免财务补偿任务执行前后发生重复计算。</p>
     *
     * @param managerUserId 当前店长用户 ID
     * @param startInclusive 周期开始时间，包含该时刻
     * @param endExclusive 周期结束时间，不包含该时刻
     */
    public long getCommissionCents(Long managerUserId, LocalDateTime startInclusive, LocalDateTime endExclusive) {
        if (startInclusive == null || endExclusive == null || !startInclusive.isBefore(endExclusive)) {
            return 0L;
        }
        Long storeId = resolveStoreId(managerUserId);
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(baseStoreWrapper(managerUserId, storeId)
            .eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION)
            .in(DistFinanceLedger::getLedgerStatus, COMMISSION_STATUSES)
            .ge(DistFinanceLedger::getOccurredTime, startInclusive)
            .lt(DistFinanceLedger::getOccurredTime, endExclusive));
        long ledgerAmount = sumEffectiveAmounts((ledgers == null ? List.<DistFinanceLedger>of() : ledgers).stream()
            .filter(ledger -> Objects.equals(storeId, ledger.getStoreId()))
            .filter(ledger -> Objects.equals(managerUserId, ledger.getBeneficiaryUserId()))
            .filter(ledger -> LEDGER_TYPE_COMMISSION.equals(ledger.getLedgerType()))
            .filter(ledger -> !isSettlementTaxLedger(ledger))
            // 荐店奖励单独展示，不能混入门店经营佣金周期指标。
            .filter(ledger -> COMMISSION_STATUSES.contains(ledger.getLedgerStatus()))
            .filter(ledger -> isWithin(ledger.getOccurredTime(), startInclusive, endExclusive))
            .collect(Collectors.collectingAndThen(Collectors.toList(), rows -> toAppLedgerVos(rows, false))));

        List<DistIncomeAllocation> allocations = incomeAllocationMapper.selectList(baseAllocationWrapper(managerUserId, storeId));
        long unledgeredAmount = (allocations == null ? List.<DistIncomeAllocation>of() : allocations).stream()
            .filter(allocation -> isUnledgeredCommissionAllocation(allocation, storeId, managerUserId))
            .filter(allocation -> isWithin(allocationOccurredTime(allocation), startInclusive, endExclusive))
            .map(DistIncomeAllocation::getAdjustedAmountCents)
            .mapToLong(Long::longValue)
            .sum();
        return ledgerAmount + unledgeredAmount;
    }

    public List<StoreRevenueTrendVO> getTrend(Long managerUserId, AppFinanceTrendQueryDTO queryDTO) {
        Long storeId = resolveStoreId(managerUserId);
        TrendWindow trendWindow = resolveTrendWindow(queryDTO);
        return revenueDailySnapshotMapper.selectTrend(storeId,
            trendWindow.startTime().toLocalDate(), trendWindow.endTimeExclusive().minusNanos(1).toLocalDate());
    }

    public List<AppFinanceLedgerVO> getRecentIncome(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        LocalDateTime recentStart = LocalDate.now().minusDays(6).atStartOfDay();
        LocalDateTime nowExclusive = LocalDateTime.now().plusNanos(1);

        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(managerUserId, storeId)
            .ge(DistFinanceLedger::getOccurredTime, recentStart)
            .lt(DistFinanceLedger::getOccurredTime, nowExclusive)
            .gt(DistFinanceLedger::getAmountCents, 0L)
            .orderByDesc(DistFinanceLedger::getOccurredTime)
            .orderByDesc(DistFinanceLedger::getId)
            .last("LIMIT 7");
        List<AppFinanceLedgerVO> recent = new ArrayList<>(toAppLedgerVos(ledgerMapper.selectList(wrapper)));

        // 订单收益归属在财务台账生成前已经是门店可见的最新收益事实；首页不能只查台账，
        // 否则详情页显示的 pending/eligible 记录会在上级财务中心列表中丢失。
        List<DistIncomeAllocation> allocations = incomeAllocationMapper.selectList(
            new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getStoreId, storeId)
                .eq(DistIncomeAllocation::getBeneficiaryUserId, managerUserId)
                .eq(DistIncomeAllocation::getSettlementMode, "order")
                .eq(DistIncomeAllocation::getVisibilityScope, "beneficiary_order")
                .in(DistIncomeAllocation::getRoleLevel, "salesman", "store", "manager")
                .in(DistIncomeAllocation::getAllocationStatus, STATUS_PENDING, STATUS_ELIGIBLE)
                .isNull(DistIncomeAllocation::getLedgerId)
                .gt(DistIncomeAllocation::getAdjustedAmountCents, 0L));
        Map<Long, String> orderTypes = loadVehicleOrderTypes(allocations);
        allocations.stream()
            .map(allocation -> toRecentAllocation(allocation, recentStart, nowExclusive, orderTypes))
            .filter(java.util.Objects::nonNull)
            .forEach(recent::add);

        return recent.stream()
            .sorted(Comparator.comparing(AppFinanceLedgerVO::getOccurredTime,
                Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AppFinanceLedgerVO::getId,
                    Comparator.nullsLast(Comparator.reverseOrder())))
            .limit(7)
            .toList();
    }

    private AppFinanceLedgerVO toRecentAllocation(DistIncomeAllocation allocation,
                                                   LocalDateTime recentStart,
                                                   LocalDateTime nowExclusive,
                                                   Map<Long, String> orderTypes) {
        LocalDateTime occurredTime = allocation.getEligibleTime();
        if (occurredTime == null && allocation.getCreateTime() != null) {
            occurredTime = allocation.getCreateTime().toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
        }
        if (occurredTime == null || occurredTime.isBefore(recentStart) || !occurredTime.isBefore(nowExclusive)) {
            return null;
        }
        return AppFinanceLedgerVO.builder()
            // 前端以 recordSource + id 作为稳定键，无需篡改真实主键，详情接口可直接回查。
            .id(allocation.getId())
            .recordSource("allocation")
            .estimated(true)
            .displayStatus(allocationDisplayStatus(allocation.getAllocationStatus()))
            .ledgerType(LEDGER_TYPE_COMMISSION)
            .businessType(orderTypes.getOrDefault(allocation.getOrderId(), "new_car"))
            .sourceType("car_order_commission")
            .sourceNo(allocation.getOrderNo())
            .beneficiaryName(allocation.getBeneficiaryName())
            .amountCents(allocation.getAdjustedAmountCents())
            .grossAmountCents(allocation.getAdjustedAmountCents())
            .netAmountCents(allocation.getAdjustedAmountCents())
            .effectiveAmountCents(allocation.getAdjustedAmountCents())
            .ledgerStatus(allocation.getAllocationStatus())
            .occurredTime(occurredTime)
            .availableTime(null)
            .build();
    }

    public AppFinanceDetailPageVO getDetail(Long managerUserId, AppFinanceDetailQueryDTO queryDTO) {
        DetailQueryContext context = resolveDetailQueryContext(managerUserId, queryDTO);
        List<AppFinanceLedgerVO> records = listUnifiedDetailRecords(managerUserId, context);
        long totalIncomeCents = records.stream().map(this::effectiveAmountCents)
            .filter(amount -> amount != null && amount > 0).mapToLong(Long::longValue).sum();
        long totalExpenseCents = records.stream().map(this::effectiveAmountCents)
            .filter(amount -> amount != null && amount < 0).mapToLong(amount -> -amount).sum();
        int fromIndex = Math.min((context.pageNum() - 1) * context.pageSize(), records.size());
        int toIndex = Math.min(fromIndex + context.pageSize(), records.size());
        long total = records.size();

        return AppFinanceDetailPageVO.builder()
            .total(total)
            .pages(total == 0 ? 0L : (total + context.pageSize() - 1) / context.pageSize())
            .current((long) context.pageNum())
            .size((long) context.pageSize())
            .totalIncomeCents(totalIncomeCents)
            .totalExpenseCents(totalExpenseCents)
            .records(records.subList(fromIndex, toIndex))
            .build();
    }

    /** 导出复用页面的统一记录投影，避免报表遗漏待生效佣金或与列表金额不一致。 */
    public List<AppFinanceDetailExportVO> listDetailExport(Long managerUserId, AppFinanceDetailQueryDTO queryDTO) {
        DetailQueryContext context = resolveDetailQueryContext(managerUserId, queryDTO);
        return listUnifiedDetailRecords(managerUserId, context).stream()
            .map(this::toDetailExportVO)
            .toList();
    }

    /** 根据记录来源和主键读取详情，服务端再次验证店长、门店及收益归属，支持页面刷新和深链。 */
    public AppFinanceLedgerVO getDetailRecord(Long managerUserId, String recordSource, Long id) {
        Long storeId = resolveStoreId(managerUserId);
        if (id == null || id <= 0) {
            throw new ServiceException("收益记录不存在");
        }
        if ("ledger".equals(recordSource)) {
            DistFinanceLedger ledger = ledgerMapper.selectOne(baseStoreWrapper(managerUserId, storeId)
                .eq(DistFinanceLedger::getId, id));
            if (ledger == null) throw new ServiceException("收益记录不存在或无权查看");
            if (isSettlementTaxLedger(ledger)) {
                // 代扣税台账只作为结算主收益的关联审计明细，深链到旧税务流水时也回到主收益详情，
                // 避免门店端看到一笔孤立的负向“收益”记录。
                if (ledger.getSettlementId() == null) throw new ServiceException("扣税记录缺少结算关联");
                DistFinanceLedger grossLedger = ledgerMapper.selectOne(baseStoreWrapper(managerUserId, storeId)
                    .eq(DistFinanceLedger::getSettlementId, ledger.getSettlementId())
                    .ne(DistFinanceLedger::getSourceType, SOURCE_SETTLEMENT_TAX)
                    .orderByAsc(DistFinanceLedger::getId).last("LIMIT 1"));
                if (grossLedger == null) throw new ServiceException("结算收益记录不存在或无权查看");
                return toAppLedgerVos(List.of(grossLedger)).get(0);
            }
            return toAppLedgerVos(List.of(ledger)).get(0);
        }
        if ("allocation".equals(recordSource)) {
            DistIncomeAllocation allocation = incomeAllocationMapper.selectOne(baseAllocationWrapper(managerUserId, storeId)
                .eq(DistIncomeAllocation::getId, id));
            if (allocation == null) throw new ServiceException("收益记录不存在或无权查看");
            return toAllocationVO(allocation, loadVehicleOrderTypes(List.of(allocation)));
        }
        throw new ServiceException("不支持的收益记录来源");
    }

    public SalesmanWithdrawalOverviewVO getWithdrawalOverview(Long managerUserId) {
        DistUser manager = requireStoreManager(managerUserId);
        List<DistFinanceLedger> ledgers = listWithdrawableLedgers(manager.getId(), manager.getStoreId());
        // 可提现余额由原始税前收益与同 settlementId 的负向代扣税台账相加得到；
        // 这里不能再把每条收益的 effectiveAmountCents 与扣税台账重复相减。
        long availableAmount = ledgers.stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value)
            .sum();
        long pendingSettlementAmount = listPendingSettlementLedgers(manager.getId(), manager.getStoreId()).stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value)
            .sum();
        boolean hasPendingWithdrawal = hasPendingStoreWithdrawal(manager.getStoreId(), manager.getId());
        DistFinanceWithdrawal latestWithdrawal = loadLatestStoreWithdrawal(manager.getStoreId(), manager.getId());
        var config = deliveryRuleConfigService.getConfig();
        Long threshold = config == null ? 0L : config.getWithdrawThresholdCents();
        return SalesmanWithdrawalOverviewVO.builder()
            .availableAmountCents(availableAmount)
            .pendingSettlementAmountCents(pendingSettlementAmount)
            .withdrawThresholdCents(threshold == null ? 0L : threshold)
            .bankCard(bankCardService.getCurrentBankCard(manager.getId()))
            .hasPendingWithdrawal(hasPendingWithdrawal)
            .latestWithdrawalNo(latestWithdrawal == null ? null : latestWithdrawal.getWithdrawalNo())
            .latestWithdrawalStatus(latestWithdrawal == null ? null : latestWithdrawal.getAuditStatus())
            .estimatedArrivalText("1-3个工作日到账")
            .build();
    }

    public SalesmanWithdrawalResultVO createWithdrawal(Long managerUserId) {
        return createWithdrawal(managerUserId, null);
    }

    public SalesmanWithdrawalResultVO createWithdrawal(Long managerUserId, String payoutChannel) {
        return createWithdrawal(managerUserId, payoutChannel, null);
    }

    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public SalesmanWithdrawalResultVO createWithdrawal(Long managerUserId, String payoutChannel, Long payoutAccountId) {
        return createWithdrawal(managerUserId, payoutChannel, payoutAccountId, null);
    }

    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public SalesmanWithdrawalResultVO createWithdrawal(Long managerUserId, String payoutChannel, Long payoutAccountId, String clientRequestId) {
        DistUser manager = requireStoreManager(managerUserId);
        String requestKey = clientRequestId == null ? null : fullWithdrawalRequests.key(clientRequestId, manager.getStoreId());
        var replay = requestKey == null ? null : fullWithdrawalRequests.replay(manager.getId(), requestKey, payoutChannel, payoutAccountId, manager.getStoreId());
        if (replay != null) return FullWithdrawalRequestService.result(replay);
        if (com.ruoyi.server.enums.WithdrawalPayoutChannel.fromValue(payoutChannel) == com.ruoyi.server.enums.WithdrawalPayoutChannel.BANK_TRANSFER
            && bankCardService.getCurrentBankCardEntity(manager.getId()) == null) {
            throw new ServiceException("请先绑定提现银行卡");
        }
        // 提现单创建会冻结台账。先阻止同一店长重复申请，避免并发点击时产生两笔待处理申请；
        // 财务中心仍保留台账状态的 CAS 校验，作为跨请求并发情况下的最终兜底。
        if (hasPendingStoreWithdrawal(manager.getStoreId(), manager.getId())) {
            throw new ServiceException("您已有一笔提现申请正在处理中，请等待审核完成后再发起");
        }
        List<DistFinanceLedger> ledgers = listWithdrawableLedgers(manager.getId(), manager.getStoreId());
        if (ledgers.isEmpty()) {
            throw new ServiceException("当前没有可提现收益");
        }
        // 服务端金额以可提现原始台账组的代数和为准（税前收益 + 负向扣税台账），与提现冻结金额一致。
        long availableAmount = ledgers.stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value)
            .sum();
        var config = deliveryRuleConfigService.getConfig();
        Long configuredThreshold = config == null ? 0L : config.getWithdrawThresholdCents();
        long threshold = configuredThreshold == null ? 0L : configuredThreshold;
        if (availableAmount < threshold) {
            throw new ServiceException("当前可提现金额未达到最低提现门槛");
        }
        // 门店端只支持全部提现，金额和台账范围只能以创建瞬间的服务端查询结果为准。
        // 因此接口不接收客户端金额，避免页面余额过期或请求篡改造成申请金额与冻结台账不一致。
        FinanceWithdrawalCreateDTO dto = new FinanceWithdrawalCreateDTO();
        dto.setApplicantUserId(manager.getId());
        dto.setApplyAmountCents(availableAmount);
        dto.setLedgerIds(ledgers.stream().map(DistFinanceLedger::getId).toList());
        dto.setPayoutChannel(payoutChannel);
        dto.setPayoutAccountId(payoutAccountId);
        dto.setClientRequestId(requestKey);
        dto.setRemark("门店端提现申请");
        Long withdrawalId = financeCenterService.createWithdrawal(dto);
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(withdrawalId);
        return FullWithdrawalRequestService.result(withdrawal);
    }

    /** 查询当前门店店长统一佣金钱包的提现记录及全量摘要。 */
    public AppFinanceWithdrawalHistoryPageVO listWithdrawalHistory(Long managerUserId, String status,
                                                                    Integer pageNum, Integer pageSize) {
        DistUser manager = requireStoreManager(managerUserId);
        String statusGroup = normalizeWithdrawalStatusGroup(status);
        int normalizedPageNum = PageUtils.normalizePageNum(pageNum);
        int normalizedPageSize = PageUtils.normalizePageSize(pageSize, 20, 100);
        IPage<DistFinanceWithdrawal> page = withdrawalMapper.selectStoreWithdrawalPage(
            new Page<>(normalizedPageNum, normalizedPageSize), manager.getStoreId(), manager.getId(), statusGroup);
        AppFinanceWithdrawalHistorySummaryVO summary = withdrawalMapper.selectStoreWithdrawalSummary(
            manager.getStoreId(), manager.getId());
        var records = page.getRecords().stream().map(this::toFinanceWithdrawalVO).toList();
        payoutHistory.enrich(page.getRecords(), records);
        return AppFinanceWithdrawalHistoryPageVO.builder()
            .total(page.getTotal()).pages(page.getPages()).current(page.getCurrent()).size(page.getSize())
            .records(records)
            .paidAmountCents(summary == null || summary.getPaidAmountCents() == null ? 0L : summary.getPaidAmountCents())
            .applicationCount(summary == null || summary.getApplicationCount() == null ? 0L : summary.getApplicationCount())
            .processingAmountCents(summary == null || summary.getProcessingAmountCents() == null ? 0L : summary.getProcessingAmountCents())
            .build();
    }

    private DetailQueryContext resolveDetailQueryContext(Long managerUserId, AppFinanceDetailQueryDTO queryDTO) {
        Long storeId = resolveStoreId(managerUserId);
        String detailTab = normalizeDetailTab(queryDTO == null ? null : queryDTO.getTab());
        String detailType = normalizeDetailType(queryDTO == null ? null : queryDTO.getType());
        MonthWindow monthWindow = resolveMonthWindow(queryDTO == null ? null : queryDTO.getMonth());
        int pageNum = PageUtils.normalizePageNum(queryDTO == null ? null : queryDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(queryDTO == null ? null : queryDTO.getPageSize(), 20, 100);

        LambdaQueryWrapper<DistFinanceLedger> wrapper = baseStoreWrapper(managerUserId, storeId)
            .ne(DistFinanceLedger::getSourceType, SOURCE_SETTLEMENT_TAX)
            .ge(DistFinanceLedger::getOccurredTime, monthWindow.startTime())
            .lt(DistFinanceLedger::getOccurredTime, monthWindow.endTimeExclusive());

        applyDetailTabFilter(wrapper, detailTab);
        applyDetailTypeFilter(wrapper, detailType);

        wrapper
            .orderByDesc(DistFinanceLedger::getOccurredTime)
            .orderByDesc(DistFinanceLedger::getId);
        return new DetailQueryContext(storeId, detailTab, detailType, monthWindow, pageNum, pageSize, wrapper);
    }

    private List<AppFinanceLedgerVO> toAppLedgerVos(List<DistFinanceLedger> ledgers) {
        return toAppLedgerVos(ledgers, true);
    }

    private List<AppFinanceLedgerVO> toAppLedgerVos(List<DistFinanceLedger> ledgers, boolean includeReferralProjection) {
        List<DistFinanceLedger> sourceLedgers = ledgers == null ? List.of() : ledgers;
        Map<Long, List<DistFinanceLedger>> settlementGroups = loadSettlementGroups(sourceLedgers);
        Map<Long, DistFinanceSettlement> settlements = loadSettlements(sourceLedgers);
        Map<Long, DistFinanceSettlementTaxItem> settlementTaxItems = loadSettlementTaxItems(sourceLedgers);
        Map<Long, DistFinanceLedger> taxLedgers = loadTaxLedgers(settlements.keySet());
        return sourceLedgers.stream().map(ledger -> {
            var builder = AppFinanceLedgerVO.builder()
            .id(ledger.getId())
            .recordSource("ledger")
            .estimated(false)
            .displayStatus(ledgerDisplayStatus(ledger.getLedgerStatus()))
            .ledgerNo(ledger.getLedgerNo())
            .ledgerType(ledger.getLedgerType())
            .businessType(ledger.getBusinessType())
            .sourceType(ledger.getSourceType())
            .sourceNo(ledger.getSourceNo())
            .beneficiaryName(ledger.getBeneficiaryName())
            .amountCents(ledger.getAmountCents())
            .ledgerStatus(ledger.getLedgerStatus())
            .occurredTime(ledger.getOccurredTime())
            .availableTime(ledger.getAvailableTime());
            if (!isSettlementTaxLedger(ledger) && ledger.getSettlementId() != null) {
                var settlement = settlements.get(ledger.getSettlementId());
                if (settlement != null) {
                    long gross = ledger.getAmountCents() == null ? 0L : ledger.getAmountCents();
                    long settlementGross = settlementGrossAmount(settlement, settlementGroups.get(ledger.getSettlementId()));
                    long settlementTax = settlement.getFinalTaxCents() == null ? 0L : settlement.getFinalTaxCents();
                    DistFinanceSettlementTaxItem taxItem = settlementTaxItems.get(ledger.getId());
                    // 新核税流程保存了逐笔最终税额，优先使用它；历史结算没有明细时再按结算单税额比例兼容展示。
                    long tax = taxItem != null && taxItem.getTaxAmountCents() != null
                        ? taxItem.getTaxAmountCents()
                        : allocateUnreviewedSettlementTax(settlementTax, gross, settlementGross,
                            settlementGroups.get(ledger.getSettlementId()), ledger.getId(), settlementTaxItems);
                    long net = gross - tax;
                    String taxReason = settlement.getRemark();
                    if ((taxReason == null || taxReason.isBlank())
                        && settlement.getTaxAdjustmentCents() != null && settlement.getTaxAdjustmentCents() != 0L) {
                        taxReason = "含人工调整税额";
                    }
                    builder.grossAmountCents(gross)
                        .taxAmountCents(tax)
                        .netAmountCents(net)
                        .effectiveAmountCents(net)
                        .settlementNo(settlement.getSettlementNo())
                        .settlementStatus(settlement.getSettlementStatus())
                        .taxAdjustmentReason(taxReason)
                        .settledTime(settlement.getConfirmedTime())
                        .paidTime(settlement.getPaidTime());
                    DistFinanceLedger taxLedger = taxLedgers.get(settlement.getId());
                    if (taxLedger != null) builder.taxLedgerId(taxLedger.getId()).taxLedgerNo(taxLedger.getLedgerNo());
                }
            }
            // 推荐门店奖励的台账只保存 sourceId，页面需要的门店名称和推荐记录从权威来源表投影，
            // 避免前端凭来源编号猜测门店，也不改变原始台账审计字段。
            if (includeReferralProjection && "referral_income".equals(ledger.getSourceType())
                && ledger.getSourceId() != null && referralIncomeDetailMapper != null) {
                DistReferralIncomeDetail income = referralIncomeDetailMapper.selectById(ledger.getSourceId());
                DistReferralRecord referral = income == null || income.getReferralRecordId() == null
                    || referralRecordService == null ? null : referralRecordService.getById(income.getReferralRecordId());
                if (referral != null) {
                    Long promotionStoreId = referral.getRefereeStoreId() != null
                        ? referral.getRefereeStoreId() : income.getStoreId();
                    String promotionStoreName = referral.getStoreName();
                    if ((promotionStoreName == null || promotionStoreName.isBlank())
                        && promotionStoreId != null && distStoreService != null) {
                        DistStore promotedStore = distStoreService.getById(promotionStoreId);
                        promotionStoreName = promotedStore == null ? null : promotedStore.getStoreName();
                    }
                    builder.promotionStoreId(promotionStoreId)
                        .promotionStoreName(promotionStoreName)
                        .promotionRecordId(referral.getId())
                        .promotionContractStatus(Integer.valueOf(1).equals(referral.getStoreSigned()) ? "signed" : "pending")
                        .promotionSignedTime(referral.getStoreSignedTime());
                }
            }
            return builder.build();
        }).toList();
    }

    /** 一次读取本批记录涉及的全部结算台账，支持跨分页时仍按整张结算单正确分摊税额。 */
    private Map<Long, List<DistFinanceLedger>> loadSettlementGroups(List<DistFinanceLedger> ledgers) {
        Set<Long> settlementIds = ledgers.stream()
            .map(DistFinanceLedger::getSettlementId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        if (settlementIds.isEmpty()) return Map.of();
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .in(DistFinanceLedger::getSettlementId, settlementIds)
            .ne(DistFinanceLedger::getSourceType, SOURCE_SETTLEMENT_TAX)
            .orderByAsc(DistFinanceLedger::getId))
            .stream()
            .collect(Collectors.groupingBy(DistFinanceLedger::getSettlementId));
    }

    private Map<Long, DistFinanceSettlement> loadSettlements(List<DistFinanceLedger> ledgers) {
        if (settlementMapper == null) return Map.of();
        Set<Long> settlementIds = ledgers.stream()
            .map(DistFinanceLedger::getSettlementId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        if (settlementIds.isEmpty()) return Map.of();
        return settlementMapper.selectBatchIds(settlementIds).stream()
            .collect(Collectors.toMap(DistFinanceSettlement::getId, item -> item, (first, ignored) -> first));
    }

    private Map<Long, DistFinanceSettlementTaxItem> loadSettlementTaxItems(List<DistFinanceLedger> ledgers) {
        if (settlementTaxItemMapper == null || ledgers == null || ledgers.isEmpty()) return Map.of();
        Set<Long> settlementIds = ledgers.stream()
            .map(DistFinanceLedger::getSettlementId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        if (settlementIds.isEmpty()) return Map.of();
        return settlementTaxItemMapper.selectList(new LambdaQueryWrapper<DistFinanceSettlementTaxItem>()
                .in(DistFinanceSettlementTaxItem::getSettlementId, settlementIds))
            .stream()
            .filter(item -> item.getLedgerId() != null)
            .collect(Collectors.toMap(DistFinanceSettlementTaxItem::getLedgerId, item -> item,
                (first, ignored) -> first));
    }

    private Map<Long, DistFinanceLedger> loadTaxLedgers(Set<Long> settlementIds) {
        if (settlementIds.isEmpty()) return Map.of();
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .in(DistFinanceLedger::getSettlementId, settlementIds)
            .eq(DistFinanceLedger::getSourceType, SOURCE_SETTLEMENT_TAX)
            .orderByDesc(DistFinanceLedger::getId))
            .stream()
            .collect(Collectors.toMap(DistFinanceLedger::getSettlementId, item -> item, (first, ignored) -> first));
    }

    private long settlementGrossAmount(DistFinanceSettlement settlement, List<DistFinanceLedger> group) {
        long groupGross = group == null ? 0L : group.stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value)
            .sum();
        if (groupGross != 0L) return groupGross;
        if (settlement.getGrossAmountCents() != null) return settlement.getGrossAmountCents();
        return settlement.getTotalAmountCents() == null ? 0L : settlement.getTotalAmountCents();
    }

    private long allocateSettlementTax(long settlementTax, long ledgerGross, long settlementGross,
                                       List<DistFinanceLedger> group, Long ledgerId) {
        if (settlementTax == 0L || ledgerGross == 0L || settlementGross == 0L) return 0L;
        if (group != null && ledgerId != null) {
            long allocatedBefore = 0L;
            for (int index = 0; index < group.size(); index++) {
                DistFinanceLedger sibling = group.get(index);
                if (Objects.equals(sibling.getId(), ledgerId)) {
                    // 最后一条实际使用剩余税额，保证同一结算单所有行分摊之和与结算快照完全一致。
                    return index == group.size() - 1
                        ? settlementTax - allocatedBefore
                        : Math.round((double) settlementTax * ledgerGross / settlementGross);
                }
                long siblingGross = sibling.getAmountCents() == null ? 0L : sibling.getAmountCents();
                allocatedBefore += Math.round((double) settlementTax * siblingGross / settlementGross);
            }
        }
        return Math.round((double) settlementTax * ledgerGross / settlementGross);
    }

    private long allocateUnreviewedSettlementTax(long settlementTax, long ledgerGross, long settlementGross,
                                                  List<DistFinanceLedger> group, Long ledgerId,
                                                  Map<Long, DistFinanceSettlementTaxItem> taxItems) {
        if (group == null || taxItems == null || taxItems.isEmpty()) {
            return allocateSettlementTax(settlementTax, ledgerGross, settlementGross, group, ledgerId);
        }
        List<DistFinanceLedger> unreviewed = group.stream()
            .filter(item -> !taxItems.containsKey(item.getId())
                || taxItems.get(item.getId()).getTaxAmountCents() == null)
            .toList();
        if (unreviewed.isEmpty()) return 0L;
        long reviewedTax = group.stream()
            .map(item -> taxItems.get(item.getId()))
            .filter(Objects::nonNull)
            .map(DistFinanceSettlementTaxItem::getTaxAmountCents)
            .filter(Objects::nonNull)
            .mapToLong(Long::longValue)
            .sum();
        long remainingTax = Math.max(0L, settlementTax - reviewedTax);
        long unreviewedGross = unreviewed.stream()
            .map(DistFinanceLedger::getAmountCents)
            .mapToLong(value -> value == null ? 0L : value)
            .sum();
        return allocateSettlementTax(remainingTax, ledgerGross, unreviewedGross, unreviewed, ledgerId);
    }

    /**
     * 将台账和仍未入账的正向佣金归属投影为一个列表。合并在服务端完成，前端不可再自行补记录，
     * 从而保证页码、合计、筛选和导出看到的是同一组业务事实。
     */
    private List<AppFinanceLedgerVO> listUnifiedDetailRecords(Long managerUserId, DetailQueryContext context) {
        List<AppFinanceLedgerVO> records = new ArrayList<>(toAppLedgerVos(ledgerMapper.selectList(context.wrapper())));
        if (shouldIncludePendingAllocations(context.detailTab(), context.detailType())) {
            List<DistIncomeAllocation> allocations = incomeAllocationMapper.selectList(
                baseAllocationWrapper(managerUserId, context.storeId())).stream()
                .filter(allocation -> isWithin(allocationOccurredTime(allocation), context.monthWindow().startTime(),
                    context.monthWindow().endTimeExclusive()))
                .toList();
            Map<Long, String> orderTypes = loadVehicleOrderTypes(allocations);
            allocations.stream().map(allocation -> toAllocationVO(allocation, orderTypes)).forEach(records::add);
        }
        return records.stream()
            .sorted(Comparator.comparing(AppFinanceLedgerVO::getOccurredTime, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AppFinanceLedgerVO::getRecordSource)
                .thenComparing(AppFinanceLedgerVO::getId, Comparator.nullsLast(Comparator.reverseOrder())))
            .toList();
    }

    private Map<Long, String> loadVehicleOrderTypes(List<DistIncomeAllocation> allocations) {
        if (carOrderService == null || allocations == null || allocations.isEmpty()) return Map.of();
        List<Long> orderIds = allocations.stream().map(DistIncomeAllocation::getOrderId)
            .filter(Objects::nonNull).distinct().toList();
        if (orderIds.isEmpty()) return Map.of();
        return carOrderService.listByIds(orderIds).stream()
            .filter(order -> order.getId() != null && order.getOrderType() != null)
            .collect(Collectors.toMap(CarOrder::getId, CarOrder::getOrderType, (left, right) -> left));
    }
    private boolean shouldIncludePendingAllocations(String detailTab, String detailType) {
        return (DETAIL_TAB_INCOME.equals(detailTab) || DETAIL_TAB_PENDING.equals(detailTab))
            && (DETAIL_TYPE_ALL.equals(detailType) || DETAIL_TYPE_COMMISSION.equals(detailType));
    }

    private LambdaQueryWrapper<DistIncomeAllocation> baseAllocationWrapper(Long managerUserId, Long storeId) {
        return new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getStoreId, storeId)
            .eq(DistIncomeAllocation::getBeneficiaryUserId, managerUserId)
            .eq(DistIncomeAllocation::getSettlementMode, "order")
            .eq(DistIncomeAllocation::getVisibilityScope, "beneficiary_order")
            .in(DistIncomeAllocation::getRoleLevel, "salesman", "store", "manager")
            .in(DistIncomeAllocation::getAllocationStatus, STATUS_PENDING, STATUS_ELIGIBLE)
            .isNull(DistIncomeAllocation::getLedgerId)
            .gt(DistIncomeAllocation::getAdjustedAmountCents, 0L);
    }

    private AppFinanceLedgerVO toAllocationVO(DistIncomeAllocation allocation, Map<Long, String> orderTypes) {
        return AppFinanceLedgerVO.builder()
            .id(allocation.getId())
            .recordSource("allocation")
            .estimated(true)
            .displayStatus(allocationDisplayStatus(allocation.getAllocationStatus()))
            .ledgerType(LEDGER_TYPE_COMMISSION)
            .businessType(orderTypes.getOrDefault(allocation.getOrderId(), "new_car"))
            .sourceType("car_order_commission")
            .sourceNo(allocation.getOrderNo())
            .beneficiaryName(allocation.getBeneficiaryName())
            .amountCents(allocation.getAdjustedAmountCents())
            .grossAmountCents(allocation.getAdjustedAmountCents())
            .netAmountCents(allocation.getAdjustedAmountCents())
            .effectiveAmountCents(allocation.getAdjustedAmountCents())
            .ledgerStatus(allocation.getAllocationStatus())
            .occurredTime(allocationOccurredTime(allocation))
            .build();
    }

    /**
     * 校验尚未生成台账的订单收益归属，避免测试替身或历史数据绕过查询条件后被重复统计。
     * 生产查询已通过同等条件下推数据库，这里的再次校验用于保证服务层的业务边界完整。
     */
    private boolean isUnledgeredCommissionAllocation(DistIncomeAllocation allocation, Long storeId,
                                                       Long managerUserId) {
        if (allocation == null || !Objects.equals(storeId, allocation.getStoreId())
            || !Objects.equals(managerUserId, allocation.getBeneficiaryUserId())
            || !"order".equals(allocation.getSettlementMode())
            || !"beneficiary_order".equals(allocation.getVisibilityScope())
            || !ORDER_ALLOCATION_ROLE_LEVELS.contains(allocation.getRoleLevel())
            || !UNLEDGERED_ALLOCATION_STATUSES.contains(allocation.getAllocationStatus())
            || allocation.getLedgerId() != null) {
            return false;
        }
        Long amountCents = allocation.getAdjustedAmountCents();
        return amountCents != null && amountCents > 0L;
    }
    private LocalDateTime allocationOccurredTime(DistIncomeAllocation allocation) {
        if (allocation.getEligibleTime() != null) return allocation.getEligibleTime();
        Date createTime = allocation.getCreateTime();
        return createTime == null ? null : createTime.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
    }

    private String allocationDisplayStatus(String status) {
        return STATUS_PENDING.equals(status) ? "待生效" : "待结算";
    }

    private String ledgerDisplayStatus(String status) {
        return switch (status == null ? "" : status) {
            case STATUS_PENDING -> "冻结中";
            case STATUS_SETTLING, STATUS_AVAILABLE -> "待财务处理";
            case STATUS_SETTLED -> "可提现";
            case STATUS_WITHDRAWING -> "提现中";
            case STATUS_WITHDRAWN -> "已提现";
            default -> "已冲正";
        };
    }

    private long sumPendingActivationCents(Long storeId, Long managerUserId) {
        return incomeAllocationMapper.selectList(baseAllocationWrapper(managerUserId, storeId)).stream()
            .map(DistIncomeAllocation::getAdjustedAmountCents)
            .mapToLong(amount -> amount == null ? 0L : amount)
            .sum();
    }

    private AppFinanceDetailExportVO toDetailExportVO(AppFinanceLedgerVO record) {
        AppFinanceDetailExportVO export = new AppFinanceDetailExportVO();
        export.setOccurredTime(record.getOccurredTime());
        export.setLedgerTypeName(LEDGER_TYPE_COMMISSION.equals(record.getLedgerType()) ? "佣金收入" : record.getLedgerType());
        export.setSourceNo(record.getSourceNo());
        export.setLedgerNo(record.getLedgerNo());
        export.setRecordSourceName(Boolean.TRUE.equals(record.getEstimated()) ? "待生效预估" : "已入账台账");
        export.setAmount(java.math.BigDecimal.valueOf(effectiveAmountCents(record), 2));
        if (record.getGrossAmountCents() != null) export.setGrossAmount(java.math.BigDecimal.valueOf(record.getGrossAmountCents(), 2));
        if (record.getTaxAmountCents() != null) export.setTaxAmount(java.math.BigDecimal.valueOf(record.getTaxAmountCents(), 2));
        if (record.getNetAmountCents() != null) export.setNetAmount(java.math.BigDecimal.valueOf(record.getNetAmountCents(), 2));
        export.setLedgerStatusName(record.getDisplayStatus());
        return export;
    }

    /**
     * 页面、汇总和导出统一使用结算后的生效金额；历史台账没有结算投影时回退到原始金额。
     */
    private Long effectiveAmountCents(AppFinanceLedgerVO record) {
        if (record == null) return 0L;
        return record.getEffectiveAmountCents() == null
            ? (record.getAmountCents() == null ? 0L : record.getAmountCents())
            : record.getEffectiveAmountCents();
    }

    private FinanceWithdrawalVO toFinanceWithdrawalVO(DistFinanceWithdrawal withdrawal) {
        FinanceWithdrawalVO vo = new FinanceWithdrawalVO();
        BeanUtils.copyProperties(withdrawal, vo);
        return vo;
    }

    private boolean isStoreCashLedger(DistFinanceLedger ledger) {
        return ledger != null && (LEDGER_TYPE_COMMISSION.equals(ledger.getLedgerType())
            || LEDGER_TYPE_DELIVERY.equals(ledger.getLedgerType()));
    }

    private boolean isSettlementTaxLedger(DistFinanceLedger ledger) {
        return ledger != null && SOURCE_SETTLEMENT_TAX.equals(ledger.getSourceType());
    }

    private String normalizeWithdrawalStatusGroup(String statusGroup) {
        if (statusGroup == null || statusGroup.isBlank()) return "all";
        return switch (statusGroup) {
            case "all", "processing", "paid", "failed" -> statusGroup;
            default -> throw new ServiceException("不支持的提现记录状态筛选条件");
        };
    }

    private boolean hasPendingStoreWithdrawal(Long storeId, Long managerUserId) {
        return !withdrawalMapper.selectStoreWithdrawalPage(new Page<>(1, 1, false), storeId,
            managerUserId, "processing").getRecords().isEmpty();
    }

    private DistFinanceWithdrawal loadLatestStoreWithdrawal(Long storeId, Long managerUserId) {
        return withdrawalMapper.selectStoreWithdrawalPage(new Page<>(1, 1, false), storeId,
            managerUserId, "all").getRecords().stream().findFirst().orElse(null);
    }

    private long sumEffectiveAmounts(List<AppFinanceLedgerVO> records) {
        return records.stream()
            .map(this::effectiveAmountCents)
            .mapToLong(amount -> amount == null ? 0L : amount)
            .sum();
    }

    /**
     * 历史台账可能缺失状态。此类记录不属于任一展示状态分组，但不能因此中断财务首页。
     */
    private boolean hasLedgerStatus(Set<String> statuses, String ledgerStatus) {
        return ledgerStatus != null && statuses.contains(ledgerStatus);
    }

    private boolean isWithin(LocalDateTime occurredTime, LocalDateTime startInclusive, LocalDateTime endExclusive) {
        return occurredTime != null
            && !occurredTime.isBefore(startInclusive)
            && occurredTime.isBefore(endExclusive);
    }

    /**
     * 店长财务中心只能读取其本人作为受益人的门店台账。
     *
     * <p>业务员台账会携带相同的 {@code storeId}，仅按门店过滤会将业务员分佣错误计入
     * 店铺收入。因此所有财务中心的展示型查询都必须同时以门店和店长受益人作为边界。</p>
     */
    private LambdaQueryWrapper<DistFinanceLedger> baseStoreWrapper(Long managerUserId, Long storeId) {
        return new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .eq(DistFinanceLedger::getBeneficiaryUserId, managerUserId)
            .ne(DistFinanceLedger::getLedgerStatus, STATUS_REVERSED);
    }

    private List<DistFinanceLedger> listWithdrawableLedgers(Long managerUserId, Long storeId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .eq(DistFinanceLedger::getBeneficiaryUserId, managerUserId)
            .in(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION, LEDGER_TYPE_DELIVERY)
            .in(DistFinanceLedger::getLedgerStatus, WITHDRAWABLE_STATUSES)
            .isNull(DistFinanceLedger::getWithdrawalId)
            .orderByAsc(DistFinanceLedger::getId));
    }

    /**
     * available/settling 台账已形成收益，但仍需财务完成核税和付款后才会变为 settled。
     */
    private List<DistFinanceLedger> listPendingSettlementLedgers(Long managerUserId, Long storeId) {
        return ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .eq(DistFinanceLedger::getBeneficiaryUserId, managerUserId)
            .in(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION, LEDGER_TYPE_DELIVERY)
            .in(DistFinanceLedger::getLedgerStatus, PENDING_FINANCE_STATUSES)
            .isNull(DistFinanceLedger::getWithdrawalId)
            .orderByAsc(DistFinanceLedger::getId));
    }

    private void applyDetailTabFilter(LambdaQueryWrapper<DistFinanceLedger> wrapper, String detailTab) {
        switch (detailTab) {
            case DETAIL_TAB_INCOME -> wrapper.gt(DistFinanceLedger::getAmountCents, 0L);
            case DETAIL_TAB_EXPENSE -> wrapper.lt(DistFinanceLedger::getAmountCents, 0L);
            case DETAIL_TAB_SETTLED -> wrapper.in(DistFinanceLedger::getLedgerStatus, SETTLED_STATUSES);
            case DETAIL_TAB_PENDING -> wrapper.in(DistFinanceLedger::getLedgerStatus, PENDING_DETAIL_STATUSES);
            default -> {
            }
        }
    }

    private void applyDetailTypeFilter(LambdaQueryWrapper<DistFinanceLedger> wrapper, String detailType) {
        switch (detailType) {
            case DETAIL_TYPE_ORDER -> wrapper.eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_DELIVERY);
            case DETAIL_TYPE_COMMISSION -> wrapper.eq(DistFinanceLedger::getLedgerType, LEDGER_TYPE_COMMISSION);
            case DETAIL_TYPE_REFERRAL -> wrapper.eq(DistFinanceLedger::getSourceType, "referral_income");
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
            case DETAIL_TYPE_ALL, DETAIL_TYPE_ORDER, DETAIL_TYPE_COMMISSION, DETAIL_TYPE_REFERRAL, DETAIL_TYPE_OTHER -> detailType;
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

    private record DetailQueryContext(Long storeId, String detailTab, String detailType, MonthWindow monthWindow,
                                      int pageNum, int pageSize, LambdaQueryWrapper<DistFinanceLedger> wrapper) {
    }
}
