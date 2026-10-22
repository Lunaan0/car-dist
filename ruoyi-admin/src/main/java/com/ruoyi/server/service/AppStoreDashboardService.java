package com.ruoyi.server.service;

import com.ruoyi.server.utils.ContractDisplayText;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistAccessoryOrder;
import com.ruoyi.server.entity.domain.DistAfterSaleCase;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistOwnerSalesmanAttribution;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.entity.domain.DistServiceTechnician;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.domain.DistSalesLeadPlan;
import com.ruoyi.server.entity.dto.AppStoreDetailUpdateDTO;
import com.ruoyi.server.entity.vo.AppStoreDashboardVO;
import com.ruoyi.server.entity.vo.AppStoreDetailVO;
import com.ruoyi.server.entity.vo.AppStoreEmployeeOverviewVO;
import com.ruoyi.server.entity.vo.AppStoreEmployeeVO;
import com.ruoyi.server.entity.vo.AppStorePerformanceRankVO;
import com.ruoyi.server.entity.vo.StoreNotificationPageVO;
import com.ruoyi.server.entity.vo.StoreNotificationVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.AccessoryOrderStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.enums.SalesLeadPlanStatus;
import com.ruoyi.server.mapper.DistAccessoryOrderMapper;
import com.ruoyi.server.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.server.mapper.DistOwnerSalesmanAttributionMapper;
import com.ruoyi.server.mapper.DistReferralRecordMapper;
import com.ruoyi.server.mapper.DistRescueOrderMapper;
import com.ruoyi.server.mapper.DistSalesLeadPlanMapper;
import com.ruoyi.server.mapper.DistServiceTechnicianMapper;
import com.ruoyi.server.mapper.StoreNotificationMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 门店工作台数据聚合。
 *
 * <p>所有查询先从当前店长账号解析 storeId，后续员工和订单均使用该门店过滤。
 * 请求参数不参与数据范围判定，避免店长通过拼接员工或门店编号读取其他门店经营信息。</p>
 */
@Service
@RequiredArgsConstructor
public class AppStoreDashboardService {

    private static final ZoneId ZONE_ID = ZoneId.systemDefault();
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("MM-dd");

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final ICarOrderService carOrderService;
    private final AppFinanceService appFinanceService;
    private final IDistReferralIncomeDetailService incomeDetailService;
    private final DistReferralRecordMapper referralRecordMapper;
    private final DistSalesLeadPlanMapper salesLeadPlanMapper;
    private final AppTokenService appTokenService;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistAfterSaleCaseMapper afterSaleCaseMapper;
    private final DistFinanceLedgerMapper financeLedgerMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistOwnerSalesmanAttributionMapper ownerSalesmanAttributionMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistServiceTechnicianMapper serviceTechnicianMapper;
    private final StoreNotificationMapper storeNotificationMapper;
    private final MarketingManagerOnboardingService marketingManagerOnboardingService;
    private final DistMessageNotifyService messageNotifyService;
    private final IDistUserRoleService distUserRoleService;
    private final IDistStoreEmploymentService storeEmploymentService;

    /**
     * 门店工作台首页数据，支持按周期（今日/昨日/本周/上月）查询。
     *
     * <p>period 取值：today（今日，默认）、yesterday（昨日）、week（本周，周一到今天）、month（上月）。
     * 订单、成交、访客、新增客户和佣金收益均按所选周期统计；趋势图按所选周期展示订单量。</p>
     */
    public AppStoreDashboardVO getHome(Long managerUserId, String period) {
        StoreContext context = resolveStoreContext(managerUserId);
        LocalDate today = LocalDate.now();

        // 根据周期参数计算统计区间的起止日期
        PeriodRange range = resolvePeriodRange(today, period);
        Date rangeStart = atStartOfDay(range.start);
        Date rangeEnd = atStartOfDay(range.end.plusDays(1));

        // 趋势和首页订单量使用同一业务范围；横轴随页签的统计窗口变化，不能固定复用近七天。
        TrendRange trendRange = resolveTrendRange(today, period);
        List<BusinessOrder> trendOrders = listBusinessOrders(context.storeId,
            Date.from(trendRange.start().atZone(ZONE_ID).toInstant()),
            Date.from(trendRange.endExclusive().atZone(ZONE_ID).toInstant()));
        List<AppStoreDashboardVO.TrendItem> trends = buildTrendItems(trendRange, trendOrders);

        List<BusinessOrder> periodOrders = listBusinessOrders(context.storeId, rangeStart, rangeEnd);
        int dealCount = (int) periodOrders.stream()
            .filter(order -> order.type == BusinessOrderType.CAR && order.completed).count();
        // 佣金收益和订单指标使用同一个左闭右开周期；财务服务负责合并已落账台账与未落账收益归属。
        LocalDateTime commissionStart = range.start().atStartOfDay();
        LocalDateTime commissionEnd = range.end().plusDays(1).atStartOfDay();
        long commissionCents = appFinanceService.getCommissionCents(managerUserId, commissionStart, commissionEnd);
        int abnormalCount = (int) periodOrders.stream().filter(BusinessOrder::abnormal).count();
        int pendingCustomerCount = countPendingCustomers(context.storeId);
        int pendingWorkOrderCount = countPendingWorkOrders(context.storeId);
        int pendingReconciliationCount = countPendingReconciliations(context.storeId);
        int newCustomerCount = countNewCustomers(context.storeId, periodOrders, rangeStart);
        Set<Long> referredCustomerIds = listReferredCustomerIds(context.storeId);

        return AppStoreDashboardVO.builder()
            .storeId(context.storeId)
            .storeName(context.storeName)
            .periodLabel(range.label)
            .periodDate(range.dateDisplay)
            .trendTitle(trendRange.title())
            .trendGranularity(trendRange.granularity())
            .overview(AppStoreDashboardVO.Overview.builder()
                .orderCount(periodOrders.size()).dealCount(dealCount).commissionCents(commissionCents)
                // 现有库没有独立访客埋点，首页按全业务订单中的去重下单客户展示。
                .visitorCount((int) periodOrders.stream().map(BusinessOrder::customerUserId)
                    .filter(Objects::nonNull).distinct().count())
                .referralDealCount((int) periodOrders.stream().filter(BusinessOrder::completed)
                    .filter(order -> order.referred || referredCustomerIds.contains(order.customerUserId)).count())
                .newCustomerCount(newCustomerCount).build())
            .trends(trends)
            .todo(AppStoreDashboardVO.Todo.builder().abnormalOrderCount(abnormalCount)
                .pendingCustomerCount(pendingCustomerCount).pendingWorkOrderCount(pendingWorkOrderCount)
                .pendingReconciliationCount(pendingReconciliationCount).build())
            .build();
    }

    /**
     * 返回门店推广页顶部使用的累计经营指标。
     *
     * <p>订单数统计当前门店全部未取消购车订单，覆盖待处理、处理中和已完成订单；预计佣金直接汇总
     * 门店已生成的收益明细，排除已取消收益。收益明细在奖励事件发生时即写入，比财务台账同步更适合
     * “预计”展示。二者均不传入时间范围，避免推广页切换访客周期时误把门店历史经营数据清零。</p>
     */
    public StorePromotionTotals getPromotionTotals(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        Long completedOrderCount = carOrderService.count(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, context.storeId)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED));
        long commissionCents = sumIncomeCents(listIncomeDetails(context.storeId, null, null, null));
        return new StorePromotionTotals(
            completedOrderCount == null ? 0L : completedOrderCount, commissionCents);
    }

    /**
     * 统计当前门店仍需跟进的客户数。
     *
     * <p>首页展示的是待跟进客户，而不是待办计划条数；同一客户可能同时存在逾期计划和后续计划，
     * 因此按 leadId 去重，避免一个客户在首页被重复计数。</p>
     */
    private int countPendingCustomers(Long storeId) {
        List<DistSalesLeadPlan> plans = salesLeadPlanMapper.selectList(new LambdaQueryWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getStoreId, storeId)
            .in(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING, SalesLeadPlanStatus.OVERDUE));
        if (plans == null || plans.isEmpty()) {
            return 0;
        }
        return Math.toIntExact(plans.stream().map(DistSalesLeadPlan::getLeadId)
            .filter(Objects::nonNull).distinct().count());
    }

    /**
     * 统计门店当前需要继续处理的上门维保和道路救援工单。
     *
     * <p>仅使用订单创建或派单时固化的 storeId 作为归属口径。历史上未写入门店快照的订单不在
     * 此处猜测归属，避免把其他门店工单计入当前店长首页。</p>
     */
    private int countPendingWorkOrders(Long storeId) {
        Long maintenanceCount = maintenanceOrderMapper.selectCount(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getStoreId, storeId)
            .in(DistMaintenanceOrder::getOrderStatus, "0", "1", "2"));
        Long rescueCount = rescueOrderMapper.selectCount(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getStoreId, storeId)
            .in(DistRescueOrder::getOrderStatus, "0", "1", "2"));
        return Math.toIntExact((maintenanceCount == null ? 0L : maintenanceCount)
            + (rescueCount == null ? 0L : rescueCount));
    }

    /**
     * 待核对收益以门店收益流水的 pending 状态为事实来源。
     * 该待办是当前积压量，不随首页的今日、昨日等经营数据周期切换。
     */
    private int countPendingReconciliations(Long storeId) {
        Set<Long> storeBeneficiaryIds = listStoreBeneficiaryIds(storeId);
        if (storeBeneficiaryIds.isEmpty()) {
            return 0;
        }
        Long count = financeLedgerMapper.selectCount(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getStoreId, storeId)
            .in(DistFinanceLedger::getBeneficiaryUserId, storeBeneficiaryIds)
            .eq(DistFinanceLedger::getLedgerType, "commission")
            .in(DistFinanceLedger::getLedgerStatus, "pending", "settling"));
        return Math.toIntExact(count == null ? 0L : count);
    }

    /**
     * 统计首次在当前门店下单且首单落入所选周期的客户数。
     *
     * <p>先从周期订单提取候选客户，再仅查询这些客户在周期开始前是否已有本门店订单。这样“新增客户”
     * 不会与“下单客户”永远相同，也不会因为客户曾在其他门店消费而错误排除。</p>
     */
    private int countNewCustomers(Long storeId, List<BusinessOrder> periodOrders, Date rangeStart) {
        List<Long> periodCustomerIds = periodOrders.stream().map(BusinessOrder::customerUserId)
            .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (periodCustomerIds.isEmpty()) {
            return 0;
        }
        List<BusinessOrder> priorOrders = listBusinessOrders(storeId, null, rangeStart).stream()
            .filter(order -> periodCustomerIds.contains(order.customerUserId)).toList();
        if (priorOrders == null || priorOrders.isEmpty()) {
            return periodCustomerIds.size();
        }
        long existingCustomerCount = priorOrders.stream().map(BusinessOrder::customerUserId)
            .filter(Objects::nonNull).distinct().count();
        return Math.toIntExact(periodCustomerIds.size() - existingCustomerCount);
    }

    /**
     * 查询当前店长本人可见的工作台通知。
     *
     * <p>通知以接收人账号为边界，而非由客户端提供门店编号决定范围；先解析店长所属有效门店，
     * 可避免停用账号或停用门店继续读取工作台数据。</p>
     */
    public StoreNotificationPageVO listNotifications(Long managerUserId, Integer pageNum, Integer pageSize,
                                                      String category, String readStatus, String sceneCode) {
        resolveStoreContext(managerUserId);
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        String normalizedStatus = normalizeNotificationReadStatus(readStatus);
        String normalizedCategory = normalizeNotificationCategory(category);
        String normalizedSceneCode = messageNotifyService.normalizeSceneCode(sceneCode);
        long total = storeNotificationMapper.countNotifications(managerUserId, normalizedCategory, normalizedStatus, normalizedSceneCode);
        Map<String, Long> categoryTotals = new HashMap<>();
        Map<String, Long> categoryUnreadCounts = new HashMap<>();
        for (Map<String, Object> statistic : storeNotificationMapper.selectCategoryStatistics(managerUserId)) {
            String statisticCategory = Objects.toString(statistic.get("category"), null);
            if (statisticCategory != null) {
                categoryTotals.put(statisticCategory, toLong(statistic.get("total")));
                categoryUnreadCounts.put(statisticCategory, toLong(statistic.get("unreadCount")));
            }
        }
        long offset = (long) (current - 1) * size;
        List<StoreNotificationVO> records = offset >= total ? Collections.emptyList()
            : storeNotificationMapper.selectNotificationPage(managerUserId, normalizedCategory, normalizedStatus, normalizedSceneCode, offset, size);
        return StoreNotificationPageVO.builder()
            .total(total)
            .pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current)
            .size(size)
            .unreadCount(storeNotificationMapper.countUnread(managerUserId, normalizedCategory, normalizedSceneCode))
            .categoryTotals(categoryTotals)
            .categoryUnreadCounts(categoryUnreadCounts)
            .records(records)
            .build();
    }

    /**
     * 门店消息详情始终先从当前店长的有效门店上下文校验，再按接收人账号读取。
     * 即使两个店长属于同一门店，也只能查看发给自己账号的那份收件箱副本。
     */
    @Transactional(rollbackFor = Exception.class)
    public StoreNotificationVO getNotification(Long managerUserId, Long notificationId) {
        resolveStoreContext(managerUserId);
        if (notificationId == null || storeNotificationMapper.countOwnedNotification(managerUserId, notificationId) == 0) {
            throw new ServiceException("通知不存在或无权访问");
        }
        storeNotificationMapper.markRead(managerUserId, notificationId);
        StoreNotificationVO notification = storeNotificationMapper.selectNotificationDetail(managerUserId, notificationId,
            null, null, null);
        if (notification == null) {
            throw new ServiceException("通知不存在或当前不可见");
        }
        return notification;
    }

    public long countUnreadNotifications(Long managerUserId) {
        resolveStoreContext(managerUserId);
        return storeNotificationMapper.countUnread(managerUserId, null, null);
    }

    /** 仅允许店长标记本人接收且当前仍可见的通知。 */
    @Transactional(rollbackFor = Exception.class)
    public void markNotificationRead(Long managerUserId, Long notificationId) {
        resolveStoreContext(managerUserId);
        if (notificationId == null || storeNotificationMapper.countOwnedNotification(managerUserId, notificationId) == 0) {
            throw new ServiceException("通知不存在或无权访问");
        }
        storeNotificationMapper.markRead(managerUserId, notificationId);
    }

    /**
     * 门店通知首页按分类汇总展示，点击分类卡片即代表店长已进入并查看该分类的消息流。
     * 仅接受白名单分类，避免客户端利用该接口扩大已读范围。
     */
    @Transactional(rollbackFor = Exception.class)
    public void markNotificationCategoryRead(Long managerUserId, String category) {
        resolveStoreContext(managerUserId);
        String normalizedCategory = normalizeNotificationCategory(category);
        if (normalizedCategory == null) {
            throw new ServiceException("请选择需要标记已读的通知分类");
        }
        storeNotificationMapper.markCategoryRead(managerUserId, normalizedCategory, null);
    }

    /** 标记当前店长本人可见的全部通知为已读。 */
    @Transactional(rollbackFor = Exception.class)
    public void markAllNotificationsRead(Long managerUserId) {
        resolveStoreContext(managerUserId);
        storeNotificationMapper.markAllRead(managerUserId);
    }

    /** 人员页成功打开后仅清除新人申请消息，绝不影响订单、财务和公告等其它提醒。 */
    @Transactional(rollbackFor = Exception.class)
    public void markPersonnelApplicationNotificationsRead(Long managerUserId) {
        resolveStoreContext(managerUserId);
        storeNotificationMapper.markCategoryRead(managerUserId, null,
            StorePersonnelApplicationNotificationService.SCENE_CODE);
    }

    /**
     * 返回当前店长绑定门店的可见资料。
     *
     * <p>通过专用 VO 排除推荐链、代理链、管理账号和审计字段；状态编码用于判断，
     * 同时返回中文文案供门店端直接展示。</p>
     */
    public AppStoreDetailVO getStoreDetail(Long managerUserId) {
        DistStore store = resolveStoreContext(managerUserId).store;
        return AppStoreDetailVO.builder()
            .storeName(store.getStoreName())
            .location(store.getLocation())
            .contractStatus(store.getContractStatus())
            .contractStatusText(ContractDisplayText.contractStatus(store.getContractStatus()))
            .contractNo(store.getContractNo())
            .contractUrl(store.getContractUrl())
            .signedTime(store.getSignedTime())
            .status(store.getStatus())
            .remark(store.getRemark())
            .build();
    }

    /**
     * 修改当前店长绑定门店的基础资料。
     *
     * <p>请求 DTO 只定义门店名称、地址和备注。合同、归属代理、状态等管理字段在输入层即不可提交，
     * 避免 App 端绕过后台管理权限修改门店核心归属或启停状态。</p>
     */
    public void updateStoreDetail(Long managerUserId, AppStoreDetailUpdateDTO dto) {
        StoreContext context = resolveStoreContext(managerUserId);
        if (dto == null) {
            throw new ServiceException("门店信息不能为空");
        }

        DistStore update = new DistStore();
        update.setId(context.storeId);
        update.setStoreName(dto.getStoreName());
        update.setLocation(dto.getLocation());
        update.setRemark(dto.getRemark());

        // 三个字段都未提交时直接返回成功，避免生成没有 SET 字段的更新 SQL。
        if (update.getStoreName() == null && update.getLocation() == null && update.getRemark() == null) {
            return;
        }
        if (!distStoreService.updateById(update)) {
            throw new ServiceException("修改门店信息失败");
        }
    }

    /** 周期区间：起止日期、标题和日期显示文本 */
    private record PeriodRange(LocalDate start, LocalDate end, String label, String dateDisplay) { }

    /** 工作台趋势的实际时间窗口和客户端展示元数据。 */
    private record TrendRange(LocalDateTime start, LocalDateTime endExclusive, String granularity, String title) { }

    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    /**
     * 根据周期参数解析统计区间。
     *
     * <p>支持 today / yesterday / week / month 四种周期，未知值默认按 today 处理。
     * week 取本周一到今天，month 取上月 1 号到上月最后一天。</p>
     */
    private PeriodRange resolvePeriodRange(LocalDate today, String period) {
        if (period == null) period = "today";
        return switch (period) {
            case "yesterday" -> {
                LocalDate d = today.minusDays(1);
                yield new PeriodRange(d, d, "昨日数据", d.format(DateTimeFormatter.ISO_LOCAL_DATE));
            }
            case "week" -> {
                LocalDate weekStart = today.with(DayOfWeek.MONDAY);
                yield new PeriodRange(weekStart, today, "本周数据",
                    weekStart.format(DATE_FORMATTER) + " ~ " + today.format(DATE_FORMATTER));
            }
            case "month" -> {
                LocalDate lastMonth = today.minusMonths(1);
                LocalDate monthStart = lastMonth.withDayOfMonth(1);
                LocalDate monthEnd = lastMonth.withDayOfMonth(lastMonth.lengthOfMonth());
                yield new PeriodRange(monthStart, monthEnd, "上月数据", monthStart.format(MONTH_FORMATTER));
            }
            default -> new PeriodRange(today, today, "今日数据", today.format(DateTimeFormatter.ISO_LOCAL_DATE));
        };
    }

    /**
     * 构建当前页签的全业务订单趋势，并补齐没有订单的时间桶。
     *
     * <p>今日仅展示已开始的小时，昨日固定 24 个小时；本周和上月按自然日展示。
     * 订单按创建时间归桶，和工作台“订单量”而非财务页“订单实收”保持同一事实口径。</p>
     */
    private List<AppStoreDashboardVO.TrendItem> buildTrendItems(TrendRange range, List<BusinessOrder> orders) {
        Map<String, Long> counts = orders.stream()
            .filter(order -> order.createTime != null)
            .collect(Collectors.groupingBy(order -> formatTrendBucket(
                order.createTime.toInstant().atZone(ZONE_ID).toLocalDateTime(), range.granularity()), Collectors.counting()));
        List<AppStoreDashboardVO.TrendItem> trends = new ArrayList<>();
        LocalDateTime cursor = range.start();
        while (cursor.isBefore(range.endExclusive())) {
            String bucket = formatTrendBucket(cursor, range.granularity());
            trends.add(AppStoreDashboardVO.TrendItem.builder()
                .date(bucket)
                .orderCount(Math.toIntExact(counts.getOrDefault(bucket, 0L)))
                .build());
            cursor = "hour".equals(range.granularity()) ? cursor.plusHours(1) : cursor.plusDays(1);
        }
        return trends;
    }

    private String formatTrendBucket(LocalDateTime time, String granularity) {
        return "hour".equals(granularity)
            ? String.format("%02d:00", time.getHour())
            : time.toLocalDate().format(DATE_FORMATTER);
    }

    /** 根据工作台页签计算趋势时间窗口。 */
    private TrendRange resolveTrendRange(LocalDate today, String period) {
        String normalized = period == null ? "today" : period.trim().toLowerCase();
        LocalDateTime now = LocalDateTime.now(ZONE_ID);
        return switch (normalized) {
            case "yesterday" -> new TrendRange(today.minusDays(1).atStartOfDay(), today.atStartOfDay(), "hour", "昨日订单趋势");
            case "week" -> new TrendRange(today.with(DayOfWeek.MONDAY).atStartOfDay(),
                today.plusDays(1).atStartOfDay(), "day", "本周订单趋势");
            case "month" -> {
                LocalDate lastMonth = today.minusMonths(1);
                yield new TrendRange(lastMonth.withDayOfMonth(1).atStartOfDay(),
                    today.withDayOfMonth(1).atStartOfDay(), "day", "上月订单趋势");
            }
            default -> new TrendRange(today.atStartOfDay(), now.withMinute(0).withSecond(0).withNano(0).plusHours(1),
                "hour", "今日订单趋势");
        };
    }

    /**
     * 查询门店首页统计范围内的全部业务订单。
     *
     * <p>购车、配件按下单时的门店快照归属；保养订单沿用订单中心的车主长期业务员归属；
     * 救援按派单门店快照归属。售后案件是处理流程而不是新的收费订单，不重复计数。</p>
     */
    private List<BusinessOrder> listBusinessOrders(Long storeId, Date start, Date end) {
        List<BusinessOrder> result = new ArrayList<>();

        LambdaQueryWrapper<CarOrder> carWrapper = new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, storeId)
            .ge(start != null, CarOrder::getCreateTime, start)
            .lt(end != null, CarOrder::getCreateTime, end);
        List<CarOrder> carOrders = carOrderService.list(carWrapper);
        if (carOrders != null) {
            carOrders.forEach(order -> result.add(new BusinessOrder(BusinessOrderType.CAR,
                order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId(),
                order.getCreateTime(), order.getOrderStatus() == CarOrderStatus.COMPLETED,
                order.getReferrerUserId() != null, order.getOrderStatus() == CarOrderStatus.PENDING)));
        }

        List<DistAccessoryOrder> accessoryOrders = accessoryOrderMapper.selectList(
            new LambdaQueryWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getStoreId, storeId)
                .ge(start != null, DistAccessoryOrder::getCreateTime, start)
                .lt(end != null, DistAccessoryOrder::getCreateTime, end));
        if (accessoryOrders != null) {
            accessoryOrders.forEach(order -> result.add(new BusinessOrder(BusinessOrderType.ACCESSORY,
                order.getUserId(), order.getCreateTime(),
                AccessoryOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus()), false,
                AccessoryOrderStatus.WAIT_PAY.getCode().equals(order.getOrderStatus()))));
        }

        List<DistOwnerSalesmanAttribution> attributions = ownerSalesmanAttributionMapper.selectList(
            new QueryWrapper<DistOwnerSalesmanAttribution>()
                .select("owner_user_id")
                .eq("store_id", storeId)
                .isNotNull("salesman_user_id"));
        Set<Long> attributedCustomerIds = (attributions == null ? Collections.<DistOwnerSalesmanAttribution>emptyList() : attributions)
            .stream().map(DistOwnerSalesmanAttribution::getOwnerUserId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        if (!attributedCustomerIds.isEmpty()) {
            List<DistMaintenanceOrder> maintenanceOrders = maintenanceOrderMapper.selectList(
                new LambdaQueryWrapper<DistMaintenanceOrder>()
                    .in(DistMaintenanceOrder::getUserId, attributedCustomerIds)
                    .ge(start != null, DistMaintenanceOrder::getCreateTime, start)
                    .lt(end != null, DistMaintenanceOrder::getCreateTime, end));
            if (maintenanceOrders != null) {
                maintenanceOrders.forEach(order -> result.add(new BusinessOrder(BusinessOrderType.MAINTENANCE,
                    order.getUserId(), order.getCreateTime(), "3".equals(order.getOrderStatus()), false,
                    "0".equals(order.getOrderStatus()))));
            }
        }

        List<DistRescueOrder> rescueOrders = rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getStoreId, storeId)
            .ge(start != null, DistRescueOrder::getCreateTime, start)
            .lt(end != null, DistRescueOrder::getCreateTime, end));
        if (rescueOrders != null) {
            rescueOrders.forEach(order -> result.add(new BusinessOrder(BusinessOrderType.RESCUE,
                order.getUserId(), order.getCreateTime(), "3".equals(order.getOrderStatus()), false,
                "0".equals(order.getOrderStatus()))));
        }
        return result;
    }

    /** 只汇总门店层实际受益人的佣金，排除同门店业务员个人佣金，避免重复放大门店收益。 */
    private Set<Long> listStoreBeneficiaryIds(Long storeId) {
        List<DistUser> users = distUserService.list(new QueryWrapper<DistUser>()
            .select("id")
            .eq("store_id", storeId)
            .eq("level", DistUserLevel.STORE));
        if (users == null) {
            return Collections.emptySet();
        }
        return users.stream().map(DistUser::getId).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /** 推荐客户以永久推荐归属为事实；购车订单自身的 referrer 快照仍优先直接识别。 */
    private Set<Long> listReferredCustomerIds(Long storeId) {
        List<DistOwnerSalesmanAttribution> attributions = ownerSalesmanAttributionMapper.selectList(
            new QueryWrapper<DistOwnerSalesmanAttribution>()
                .eq("store_id", storeId)
                .eq("permanent", true));
        if (attributions == null) {
            return Collections.emptySet();
        }
        return attributions.stream().map(DistOwnerSalesmanAttribution::getOwnerUserId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
    }




    private enum BusinessOrderType { CAR, ACCESSORY, MAINTENANCE, RESCUE }

    private record BusinessOrder(BusinessOrderType type, Long customerUserId, Date createTime,
                                 boolean completed, boolean referred, boolean abnormal) { }

    public List<AppStoreEmployeeVO> listEmployees(Long managerUserId, String keyword) {
        return listEmployees(managerUserId, keyword, "month");
    }

    /**
     * 返回当前门店人员，并按指定周期计算人员业绩。
     * 未传周期时沿用旧接口的本月统计口径；累计周期不添加时间下界。
     */
    public List<AppStoreEmployeeVO> listEmployees(Long managerUserId, String keyword, String statsPeriod) {
        StoreContext context = resolveStoreContext(managerUserId);
        List<DistUser> employees = listEmployeesInStore(context.storeId, managerUserId, keyword);
        EmployeeStatistics statistics = loadEmployeeStatistics(context.storeId, employees,
            resolveEmployeeStatisticsRange(statsPeriod));
        EmployeeRoles roles = loadEmployeeRoles(context.storeId, employees);
        return employees.stream().map(employee -> buildEmployee(employee, statistics, roles))
            .collect(Collectors.toList());
    }

    /** 保留无关键词重载，供不需要人员搜索的内部调用继续使用完整门店人员范围。 */
    public List<AppStoreEmployeeVO> listEmployees(Long managerUserId) {
        return listEmployees(managerUserId, null);
    }

    /**
     * 返回当前门店销售成员的基础资料。
     *
     * <p>成员管理不计算订单或佣金，但手机号仍需脱敏，且不能暴露用户实体中的组织链和账号内部字段。</p>
     */
    public List<AppStoreEmployeeVO> listStoreMembers(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        List<DistUser> employees = listEmployeesInStore(context.storeId, managerUserId);
        EmployeeRoles roles = loadEmployeeRoles(context.storeId, employees);
        return employees.stream()
            .map(member -> toMemberVo(member, roles))
            .collect(Collectors.toList());
    }

    /**
     * 同意已申请加入当前门店的业务员。
     *
     * <p>普通业务员审核通过后直接开通；车主营销主管晋升申请审核通过后先进入待签约，
     * 完成门店合作协议后才成为正式员工。</p>
     */
    public void approvePendingEmployee(Long managerUserId, Long employeeUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        DistUser employee = distUserService.getById(employeeUserId);
        if (employee == null || !Objects.equals(context.storeId, employee.getStoreId())) {
            throw new ServiceException("待确认业务员不存在或不属于当前门店");
        }
        marketingManagerOnboardingService.approve(managerUserId, context.storeId, employee);
    }

    /**
     * 拒绝申请加入当前门店的业务员。
     *
     * <p>普通业务员保留原有拒绝停用逻辑；车主营销主管申请被拒后恢复为可重新选店状态，
     * 微信车主入口不受影响。</p>
     */
    public void rejectPendingEmployee(Long managerUserId, Long employeeUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        DistUser employee = distUserService.getById(employeeUserId);
        if (employee == null || !Objects.equals(context.storeId, employee.getStoreId())) {
            throw new ServiceException("待确认业务员不存在或不属于当前门店");
        }
        marketingManagerOnboardingService.reject(managerUserId, context.storeId, employee);
    }

    public AppStoreEmployeeOverviewVO getEmployeeOverview(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        List<DistUser> employees = listEmployeesInStore(context.storeId, managerUserId);
        List<Long> activeEmployeeIds = employees.stream()
            .filter(this::isActiveEmployee)
            .map(DistUser::getId)
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
        LocalDate today = LocalDate.now();
        LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        LocalDateTime weekStartTime = weekStart.atStartOfDay();
        LocalDateTime nextWeekStartTime = weekStart.plusWeeks(1).atStartOfDay();

        int monthlyOrderCount = Math.toIntExact(carOrderService.count(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, context.storeId)
            .ge(CarOrder::getCreateTime, Date.from(monthStart.atZone(ZONE_ID).toInstant()))
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)));
        int weeklyTaskCount = Math.toIntExact(salesLeadPlanMapper.selectCount(new LambdaQueryWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getStoreId, context.storeId)
            .ge(DistSalesLeadPlan::getPlannedAt, weekStartTime)
            .lt(DistSalesLeadPlan::getPlannedAt, nextWeekStartTime)
            .in(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING, SalesLeadPlanStatus.OVERDUE)));

        return AppStoreEmployeeOverviewVO.builder()
            .activeEmployeeCount(activeEmployeeIds.size())
            .onlineEmployeeCount(appTokenService.countOnlineUsers(activeEmployeeIds))
            .monthlyOrderCount(monthlyOrderCount)
            .weeklyTaskCount(weeklyTaskCount)
            .build();
    }

    public AppStoreEmployeeVO getEmployee(Long managerUserId, Long employeeUserId) {
        return getEmployee(managerUserId, employeeUserId, "month");
    }

    /**
     * 查询人员详情并使用人员列表当前选择的统计周期；旧调用继续沿用本月口径。
     */
    public AppStoreEmployeeVO getEmployee(Long managerUserId, Long employeeUserId, String statsPeriod) {
        StoreContext context = resolveStoreContext(managerUserId);
        DistUser employee = distUserService.getById(employeeUserId);
        if (employee == null || !Objects.equals(context.storeId, employee.getStoreId())
            || (employee.getRoleType() != DistUserRoleType.SALESMAN
                && employee.getRoleType() != DistUserRoleType.OWNER)) {
            throw new ServiceException("人员不存在或不属于当前门店");
        }
        EmployeeRoles roles = loadEmployeeRoles(context.storeId, Collections.singletonList(employee));
        EmployeeStatisticsRange range = resolveEmployeeStatisticsRange(statsPeriod);
        return buildEmployee(employee,
            loadEmployeeStatistics(context.storeId, Collections.singletonList(employee), range), roles);
    }

    /**
     * 返回当前门店指定销售成员的基础资料。
     *
     * <p>人员 ID 来自路径参数，但数据范围始终以当前登录店长绑定的门店为准；只有同门店销售人员才允许返回，
     * 防止通过枚举用户 ID 读取其他门店或其他角色的用户资料。</p>
     */
    public AppStoreEmployeeVO getStoreMember(Long managerUserId, Long memberUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        DistUser member = distUserService.getById(memberUserId);
        if (member == null || !Objects.equals(context.storeId, member.getStoreId())
            || (member.getRoleType() != DistUserRoleType.SALESMAN
                && member.getRoleType() != DistUserRoleType.OWNER)) {
            throw new ServiceException("人员不存在或不属于当前门店");
        }
        return toMemberVo(member, loadEmployeeRoles(context.storeId, Collections.singletonList(member)));
    }

    /**
     * 成员管理只需要基础身份资料，不应向 App 下发用户实体中的组织链、账号和敏感字段。
     */
    private AppStoreEmployeeVO toMemberVo(DistUser member, EmployeeRoles roles) {
        boolean managerApplication = isManagerPromotionInProgress(member, roles.roleMap());
        boolean pendingApproval = "pending".equals(member.getJobStatus()) || managerApplication;
        boolean supervisor = isEffectiveMarketingManager(member, roles);
        return AppStoreEmployeeVO.builder()
            .userId(member.getId())
            .name(resolveName(member))
            .phone(maskPhone(member.getPhone()))
            .avatar(member.getAvatar())
            .jobTitle(resolveJobTitle(member, supervisor, managerApplication))
            .jobStatus(resolveJobStatus(member))
            .pendingApproval(pendingApproval)
            .marketingManagerApplication(managerApplication)
            .staffRole(supervisor ? "sales_supervisor" : "salesman")
            .applicationType(pendingApproval
                ? (managerApplication ? "sales_supervisor" : "salesman") : null)
            .build();
    }

    /**
     * 查询门店本月人员业绩排名 TOP5。
     *
     * <p>排名候选范围是当前门店的在职业务员，而不是仅限本月已有成交订单的人员。这样当门店本月
     * 成交集中在少数业务员时，零成交的在职人员仍会以 0 单、0 分出现在榜单中，页面能够展示真实的
     * 人员 TOP5；待确认、离职或停用人员不参与排名。订单仍按锁定时的推广归属 {@code referrerUserId}
     * 统计，避免把客户下单账号误当作业务员业绩。金额统一使用分返回，姓名优先取真实姓名，其次取用户名。</p>
     */
    public List<AppStorePerformanceRankVO> getPerformanceRank(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        LocalDate today = LocalDate.now();
        Date monthStart = atStartOfDay(today.withDayOfMonth(1));

        // 先确定可上榜人员，保证没有成交的在职业务员也能得到一条零业绩记录。
        List<DistUser> rankingEmployees = listEmployeesInStore(context.storeId, managerUserId).stream()
            .filter(this::isActiveEmployee)
            .filter(employee -> employee.getId() != null)
            .collect(Collectors.toList());
        if (rankingEmployees.isEmpty()) {
            return Collections.emptyList();
        }

        // 查询门店本月已完成（COMPLETED）的购车订单
        List<CarOrder> completedOrders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, context.storeId)
            .eq(CarOrder::getOrderStatus, CarOrderStatus.COMPLETED)
            .ge(CarOrder::getCreateTime, monthStart));

        // 只汇总当前候选业务员的订单；历史归属到已离职、停用或其他门店人员的订单不应影响当前榜单。
        Map<Long, DistUser> employeeById = rankingEmployees.stream()
            .collect(Collectors.toMap(DistUser::getId, employee -> employee));
        List<CarOrder> attributedOrders = (completedOrders == null ? Collections.<CarOrder>emptyList() : completedOrders).stream()
            .filter(order -> employeeById.containsKey(order.getReferrerUserId()))
            .collect(Collectors.toList());

        // 按 referrerUserId 分组，统计每人的成交订单数和成交总金额；未命中订单的候选人后续按 0 补齐。
        Map<Long, Long> dealCountByUser = attributedOrders.stream()
            .collect(Collectors.groupingBy(CarOrder::getReferrerUserId, Collectors.counting()));
        Map<Long, Long> amountByUser = attributedOrders.stream()
            .collect(Collectors.groupingBy(CarOrder::getReferrerUserId,
                Collectors.summingLong(order -> order.getTotalAmount() == null ? 0L : order.getTotalAmount())));

        // 订单数、成交额相同则按人员 ID 固定排序，避免每次刷新时零业绩人员顺序跳动。
        return rankingEmployees.stream()
            .sorted(Comparator.comparingLong((DistUser employee) -> dealCountByUser.getOrDefault(employee.getId(), 0L)).reversed()
                .thenComparing(Comparator.comparingLong((DistUser employee) -> amountByUser.getOrDefault(employee.getId(), 0L)).reversed())
                .thenComparing(DistUser::getId))
            .limit(5)
            .map(employee -> {
                Long userId = employee.getId();
                return AppStorePerformanceRankVO.builder()
                    .name(resolveName(employee))
                    .dealCount(Math.toIntExact(dealCountByUser.getOrDefault(userId, 0L)))
                    .amountCents(amountByUser.getOrDefault(userId, 0L))
                    .build();
            })
            .collect(Collectors.toList());
    }

    private EmployeeStatistics loadEmployeeStatistics(Long storeId, List<DistUser> employees) {
        return loadEmployeeStatistics(storeId, employees, resolveEmployeeStatisticsRange("month"));
    }

    private EmployeeStatistics loadEmployeeStatistics(Long storeId, List<DistUser> employees,
                                                       EmployeeStatisticsRange range) {
        List<Long> employeeUserIds = employees.stream().map(DistUser::getId).filter(Objects::nonNull).collect(Collectors.toList());
        List<CarOrder> orders = listStoreEmployeeOrders(storeId, employeeUserIds,
            range.startInclusive(), range.endExclusive());
        // car_order.user_id 是下单人，不能作为业务员业绩归属；订单创建时锁定的 referrer_user_id 才是负责业务员。
        // 查询和分组都以该字段为准，避免同一门店内其他业务员的订单被展示到当前人员详情中。
        Map<Long, List<CarOrder>> ordersByUser = orders.stream().filter(order -> order.getReferrerUserId() != null)
            .collect(Collectors.groupingBy(CarOrder::getReferrerUserId));
        Map<Long, Long> commissionByUser = listIncomeDetails(storeId, null,
                range.startInclusive(), range.endExclusive()).stream()
            .filter(item -> item.getUserId() != null)
            .collect(Collectors.groupingBy(DistReferralIncomeDetail::getUserId,
                Collectors.summingLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents())));

        // 所有人员统计字段共用同一周期，避免同一响应中不同业绩项口径不一致。
        Map<Long, Integer> accessoryCountByUser = countAccessoryOrdersBySalesman(storeId, employeeUserIds, range);
        Map<Long, Integer> afterSaleCountByUser = countAfterSaleCasesBySalesman(storeId, employeeUserIds, range);
        Map<Long, Integer> maintenanceCountByUser = countMaintenanceOrdersBySalesman(storeId, employeeUserIds, range);
        Map<Long, Integer> rescueCountByUser = countRescueOrdersBySalesman(storeId, employeeUserIds, range);
        Map<Long, Integer> referralCountByUser = countCarReferralsBySalesman(employeeUserIds, range);

        return new EmployeeStatistics(ordersByUser, commissionByUser,
            referralCountByUser, accessoryCountByUser, afterSaleCountByUser, maintenanceCountByUser, rescueCountByUser);
    }

    private AppStoreEmployeeVO buildEmployee(DistUser employee, EmployeeStatistics statistics, EmployeeRoles roles) {
        List<CarOrder> orders = statistics.ordersByUser.getOrDefault(employee.getId(), Collections.emptyList());
        int dealCount = (int) orders.stream().filter(order -> order.getOrderStatus() == CarOrderStatus.COMPLETED).count();
        long salesAmountCents = orders.stream().filter(order -> order.getOrderStatus() != CarOrderStatus.CANCELED)
            .map(CarOrder::getTotalAmount).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        long commissionCents = statistics.commissionByUser.getOrDefault(employee.getId(), 0L);
        // 从按业务员维度统计的服务类订单 Map 中取值，确保返回个人数据而非门店汇总。
        int accessoryCount = statistics.accessoryCountByUser.getOrDefault(employee.getId(), 0);
        int afterSaleCount = statistics.afterSaleCountByUser.getOrDefault(employee.getId(), 0);
        int maintenanceCount = statistics.maintenanceCountByUser.getOrDefault(employee.getId(), 0);
        int rescueCount = statistics.rescueCountByUser.getOrDefault(employee.getId(), 0);
        int referralCount = statistics.referralCountByUser.getOrDefault(employee.getId(), 0);
        int carOrderCount = orders.size();
        // “全部订单”对应详情页展示的六类业务记录总和；列表 orderCount 继续表示购车订单数。
        int allOrderCount = carOrderCount + accessoryCount + afterSaleCount + maintenanceCount + rescueCount;
        boolean managerApplication = isManagerPromotionInProgress(employee, roles.roleMap());
        boolean pendingApproval = "pending".equals(employee.getJobStatus()) || managerApplication;
        boolean supervisor = isEffectiveMarketingManager(employee, roles);
        return AppStoreEmployeeVO.builder().userId(employee.getId()).name(resolveName(employee))
            .phone(maskPhone(employee.getPhone())).avatar(employee.getAvatar()).jobTitle(resolveJobTitle(employee, supervisor, managerApplication))
            .jobStatus(resolveJobStatus(employee)).pendingApproval(pendingApproval)
            .marketingManagerApplication(managerApplication)
            .staffRole(supervisor ? "sales_supervisor" : "salesman")
            .applicationType(pendingApproval
                ? (managerApplication ? "sales_supervisor" : "salesman") : null)
            .orderCount(carOrderCount).dealCount(dealCount)
            .salesAmountCents(salesAmountCents).commissionCents(commissionCents)
            .referralCount(referralCount).allOrderCount(allOrderCount).carOrderCount(carOrderCount)
            .accessoryOrderCount(accessoryCount).afterSaleOrderCount(afterSaleCount)
            .homeServiceCount(maintenanceCount).rescueOrderCount(rescueCount).build();
    }

    private StoreContext resolveStoreContext(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null
            || Boolean.TRUE.equals(manager.getStatus())
            || (StringUtils.isNotEmpty(manager.getJobStatus()) && !"active".equals(manager.getJobStatus()))) {
            throw new ServiceException("当前账号不是已绑定门店的店长");
        }
        DistStore store = distStoreService.getById(manager.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        return new StoreContext(store.getId(), StringUtils.defaultIfBlank(store.getStoreName(), "未命名门店"), store);
    }

    private String normalizeNotificationCategory(String category) {
        if (category == null || category.isBlank() || "all".equals(category)) {
            return null;
        }
        return switch (category) {
            case "system", "customer", "order", "work_order", "finance", "operation", "equity", "work" -> category;
            default -> throw new ServiceException("不支持的通知分类：" + category);
        };
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private String normalizeNotificationReadStatus(String readStatus) {
        if (readStatus == null || readStatus.isBlank() || "all".equals(readStatus)) {
            return null;
        }
        if ("unread".equals(readStatus) || "read".equals(readStatus)) {
            return readStatus;
        }
        throw new ServiceException("通知状态只支持 all、unread 或 read");
    }

    private List<DistUser> listEmployeesInStore(Long storeId, Long managerUserId) {
        return listEmployeesInStore(storeId, managerUserId, null);
    }

    /**
     * 人员搜索先固定为当前店长所属门店，再在该范围内匹配姓名、登录名和手机号。
     * 关键词不参与门店范围判定，因此无法借由手机号或用户名读取其他门店的员工资料。
     */
    private List<DistUser> listEmployeesInStore(Long storeId, Long managerUserId, String keyword) {
        LambdaQueryWrapper<DistUser> wrapper = new LambdaQueryWrapper<DistUser>().eq(DistUser::getStoreId, storeId)
            // 车主基础身份的有效主管同样绑定 storeId，不能再因 roleType=owner 被排除。
            .in(DistUser::getRoleType, DistUserRoleType.SALESMAN, DistUserRoleType.OWNER)
            .ne(DistUser::getId, managerUserId)
            // 旧员工数据的 jobStatus 允许为空，不能直接使用 ne，否则 SQL 的 NULL 比较会误过滤它们。
            .and(statusWrapper -> statusWrapper.isNull(DistUser::getJobStatus).or().ne(DistUser::getJobStatus, "rejected"));
        if (StringUtils.isNotBlank(keyword)) {
            String normalizedKeyword = keyword.trim();
            wrapper.and(searchWrapper -> searchWrapper.like(DistUser::getRealName, normalizedKeyword)
                .or().like(DistUser::getUsername, normalizedKeyword)
                .or().like(DistUser::getPhone, normalizedKeyword));
        }
        return distUserService.list(wrapper);
    }

    private List<CarOrder> listStoreOrders(Long storeId, Date start, Date end) {
        LambdaQueryWrapper<CarOrder> wrapper = new LambdaQueryWrapper<CarOrder>().eq(CarOrder::getStoreId, storeId).ge(CarOrder::getCreateTime, start);
        if (end != null) wrapper.lt(CarOrder::getCreateTime, end);
        List<CarOrder> orders = carOrderService.list(wrapper);
        return orders == null ? Collections.emptyList() : orders;
    }

    /**
     * 查询门店内指定业务员在统计周期内归属的购车订单。
     *
     * <p>人员业绩必须使用订单锁定时的推广归属 {@code referrerUserId}，而不是下单账号
     * {@code userId}。前者对应负责业务员，后者可能是客户或其他下单主体。</p>
     */
    private List<CarOrder> listStoreEmployeeOrders(Long storeId, List<Long> employeeUserIds,
                                                   Date start, Date endExclusive) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<CarOrder> wrapper = new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, storeId)
            .in(CarOrder::getReferrerUserId, employeeUserIds)
            .ge(start != null, CarOrder::getCreateTime, start)
            .lt(endExclusive != null, CarOrder::getCreateTime, endExclusive);
        List<CarOrder> orders = carOrderService.list(wrapper);
        return orders == null ? Collections.emptyList() : orders;
    }

    /**
     * 转介绍数沿用车主端推车推荐统计口径：按推荐人和周期计数，排除已取消记录。
     */
    private Map<Long, Integer> countCarReferralsBySalesman(List<Long> employeeUserIds,
                                                            EmployeeStatisticsRange range) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DistReferralRecord> records = referralRecordMapper.selectList(
            new LambdaQueryWrapper<DistReferralRecord>()
                .in(DistReferralRecord::getReferrerId, employeeUserIds)
                .eq(DistReferralRecord::getReferralType, "car")
                .and(wrapper -> wrapper.ne(DistReferralRecord::getStatus, "cancelled")
                    .or().isNull(DistReferralRecord::getStatus))
                .ge(range.startInclusive() != null, DistReferralRecord::getCreateTime, range.startInclusive())
                .lt(range.endExclusive() != null, DistReferralRecord::getCreateTime, range.endExclusive()));
        if (records == null) {
            return Collections.emptyMap();
        }
        return records.stream()
            .filter(record -> record.getReferrerId() != null)
            .collect(Collectors.groupingBy(DistReferralRecord::getReferrerId, Collectors.summingInt(record -> 1)));
    }

    /** 收益流水是佣金的事实来源；取消流水不计入，冲正流水以负金额参与净额汇总。 */
    private List<DistReferralIncomeDetail> listIncomeDetails(Long storeId, Long userId, Date start, Date end) {
        LambdaQueryWrapper<DistReferralIncomeDetail> wrapper = new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getStoreId, storeId)
            .ne(DistReferralIncomeDetail::getIncomeStatus, "cancelled")
            .ge(start != null, DistReferralIncomeDetail::getCreateTime, start);
        if (userId != null) wrapper.eq(DistReferralIncomeDetail::getUserId, userId);
        if (end != null) wrapper.lt(DistReferralIncomeDetail::getCreateTime, end);
        List<DistReferralIncomeDetail> details = incomeDetailService.list(wrapper);
        return details == null ? Collections.emptyList() : details;
    }

    private long sumIncomeCents(List<DistReferralIncomeDetail> details) {
        return details.stream().map(DistReferralIncomeDetail::getAmountCents).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
    }

    private Date atStartOfDay(LocalDate date) { return Date.from(date.atStartOfDay(ZONE_ID).toInstant()); }

    private EmployeeStatisticsRange resolveEmployeeStatisticsRange(String statsPeriod) {
        String normalizedPeriod = StringUtils.isBlank(statsPeriod) ? "month" : statsPeriod.trim();
        LocalDate today = LocalDate.now(ZONE_ID);
        LocalDate start = switch (normalizedPeriod) {
            case "cumulative" -> null;
            case "month" -> today.withDayOfMonth(1);
            case "week" -> today.with(DayOfWeek.MONDAY);
            default -> throw new ServiceException("人员统计周期只支持 cumulative、month 或 week");
        };
        if (start == null) {
            return new EmployeeStatisticsRange(null, null);
        }
        LocalDate endExclusive = "week".equals(normalizedPeriod) ? start.plusWeeks(1) : start.plusMonths(1);
        return new EmployeeStatisticsRange(atStartOfDay(start), atStartOfDay(endExclusive));
    }

    private String resolveName(DistUser user) { return StringUtils.defaultIfBlank(user.getRealName(), StringUtils.defaultIfBlank(user.getUsername(), "未命名人员")); }
    private EmployeeRoles loadEmployeeRoles(Long storeId, List<DistUser> employees) {
        List<Long> userIds = employees.stream().map(DistUser::getId).filter(Objects::nonNull).toList();
        if (userIds.isEmpty()) {
            return new EmployeeRoles(Collections.emptyMap(), Collections.emptySet());
        }
        Map<Long, DistUserRole> roleMap = distUserRoleService.listByIds(userIds).stream()
            .filter(role -> role.getUserId() != null)
            .collect(Collectors.toMap(DistUserRole::getUserId, role -> role, (left, right) -> left));
        return new EmployeeRoles(roleMap,
            new java.util.HashSet<>(storeEmploymentService.listEffectiveManagerUserIds(storeId)));
    }

    private boolean isManagerPromotionApplicant(DistUser user, Map<Long, DistUserRole> roleMap) {
        DistUserRole role = user == null ? null : roleMap.get(user.getId());
        return role != null && MarketingManagerOnboardingService.STATUS_PENDING_REVIEW.equals(role.getMgrStatus());
    }

    /**
     * 主管申请的审核、待签状态保存在角色表，不能依赖或改写基础账号 job_status。
     * 门店人员页据此继续展示待处理申请，且不会把 pending_contract 误作为账号状态返回。
     */
    private boolean isManagerPromotionInProgress(DistUser user, Map<Long, DistUserRole> roleMap) {
        DistUserRole role = user == null ? null : roleMap.get(user.getId());
        return role != null && (MarketingManagerOnboardingService.STATUS_PENDING_REVIEW.equals(role.getMgrStatus())
            || MarketingManagerOnboardingService.STATUS_PENDING_CONTRACT.equals(role.getMgrStatus()));
    }

    private boolean isEffectiveMarketingManager(DistUser user, EmployeeRoles roles) {
        DistUserRole role = user == null ? null : roles.roleMap().get(user.getId());
        return user != null && roles.effectiveManagerIds().contains(user.getId())
            && role != null && Boolean.TRUE.equals(role.getIsMarketingMgr())
            && MarketingManagerOnboardingService.STATUS_EFFECTIVE.equals(role.getMgrStatus())
            && !Boolean.TRUE.equals(user.getStatus());
    }

    private String resolveJobTitle(DistUser user, boolean supervisor, boolean managerApplication) {
        if (managerApplication) {
            return "销售主管申请";
        }
        return supervisor ? "销售主管" : "业务员";
    }
    private String resolveJobStatus(DistUser user) {
        if ("pending".equals(user.getJobStatus())) return "待确认";
        if (MarketingManagerOnboardingService.JOB_PENDING_CONTRACT.equals(user.getJobStatus())) return "待签合作协议";
        return Boolean.TRUE.equals(user.getStatus()) || "left".equals(user.getJobStatus()) ? "离职" : "在职";
    }
    private boolean isActiveEmployee(DistUser user) { return !Boolean.TRUE.equals(user.getStatus()) && (StringUtils.isBlank(user.getJobStatus()) || "active".equals(user.getJobStatus())); }
    private String maskPhone(String phone) { return StringUtils.length(phone) == 11 ? phone.substring(0, 3) + "****" + phone.substring(7) : ""; }

    private record StoreContext(Long storeId, String storeName, DistStore store) { }
    private record EmployeeRoles(Map<Long, DistUserRole> roleMap, Set<Long> effectiveManagerIds) { }
    private record EmployeeStatisticsRange(Date startInclusive, Date endExclusive) { }
    /** 门店推广页累计指标的原始金额与数量，金额单位为分，由调用方负责展示格式化。 */
    public record StorePromotionTotals(long completedOrderCount, long expectedCommissionCents) { }

    /**
     * 按业务员维度统计指定周期的配件订单数量。
     *
     * <p>配件订单通过 {@code salesmanId} 直接归属业务员，查询时限定门店和所选周期，
     * 排除已取消订单，按业务员分组计数。</p>
     */
    private Map<Long, Integer> countAccessoryOrdersBySalesman(Long storeId, List<Long> employeeUserIds,
                                                               EmployeeStatisticsRange range) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        LambdaQueryWrapper<DistAccessoryOrder> wrapper = new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getStoreId, storeId)
            .in(DistAccessoryOrder::getSalesmanId, employeeUserIds)
            .ge(range.startInclusive() != null, DistAccessoryOrder::getCreateTime, range.startInclusive())
            .lt(range.endExclusive() != null, DistAccessoryOrder::getCreateTime, range.endExclusive())
            .ne(DistAccessoryOrder::getOrderStatus, 4);
        List<DistAccessoryOrder> orders = accessoryOrderMapper.selectList(wrapper);
        return orders.stream().filter(order -> order.getSalesmanId() != null)
            .collect(Collectors.groupingBy(DistAccessoryOrder::getSalesmanId, Collectors.summingInt(o -> 1)));
    }

    /**
     * 按业务员维度统计指定周期的售后工单数量。
     *
     * <p>售后工单通过 {@code carOrderId} 关联购车订单，再通过购车订单的 {@code referrerUserId} 归属业务员。
     * 统计周期按售后工单自身的创建时间判断，不能限制关联购车订单的创建时间，否则老车主本期产生的售后工单会漏计。</p>
     */
    private Map<Long, Integer> countAfterSaleCasesBySalesman(Long storeId, List<Long> employeeUserIds,
                                                              EmployeeStatisticsRange range) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CarOrder> carOrders = listStoreEmployeeOrders(storeId, employeeUserIds, null, null);
        if (carOrders.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> carOrderIds = carOrders.stream().map(CarOrder::getId).filter(Objects::nonNull).collect(Collectors.toList());
        if (carOrderIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DistAfterSaleCase> cases = afterSaleCaseMapper.selectList(new LambdaQueryWrapper<DistAfterSaleCase>()
            .in(DistAfterSaleCase::getCarOrderId, carOrderIds)
            .ge(range.startInclusive() != null, DistAfterSaleCase::getCreateTime, range.startInclusive())
            .lt(range.endExclusive() != null, DistAfterSaleCase::getCreateTime, range.endExclusive()));
        if (cases == null || cases.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> carOrderToSalesman = carOrders.stream()
            .filter(order -> order.getId() != null && order.getReferrerUserId() != null)
            .collect(Collectors.toMap(CarOrder::getId, CarOrder::getReferrerUserId, (a, b) -> a));
        return cases.stream()
            .filter(c -> c.getCarOrderId() != null && carOrderToSalesman.containsKey(c.getCarOrderId()))
            .collect(Collectors.groupingBy(c -> carOrderToSalesman.get(c.getCarOrderId()), Collectors.summingInt(c -> 1)));
    }

    /**
     * 按业务员维度统计指定周期的上门维保订单数量。
     *
     * <p>上门维保订单通过 {@code technicianId} 关联技师，技师通过 {@code userId} 关联业务员。
     * 先查询门店内所有技师 ID 与业务员的映射，再统计关联的维保订单，按业务员分组计数。</p>
     */
    private Map<Long, Integer> countMaintenanceOrdersBySalesman(Long storeId, List<Long> employeeUserIds,
                                                                 EmployeeStatisticsRange range) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> technicianToSalesman = buildTechnicianToSalesmanMap(storeId, employeeUserIds);
        if (technicianToSalesman.isEmpty()) {
            return Collections.emptyMap();
        }
        LambdaQueryWrapper<DistMaintenanceOrder> wrapper = new LambdaQueryWrapper<DistMaintenanceOrder>()
            .in(DistMaintenanceOrder::getTechnicianId, technicianToSalesman.keySet())
            .ge(range.startInclusive() != null, DistMaintenanceOrder::getCreateTime, range.startInclusive())
            .lt(range.endExclusive() != null, DistMaintenanceOrder::getCreateTime, range.endExclusive());
        List<DistMaintenanceOrder> orders = maintenanceOrderMapper.selectList(wrapper);
        return orders.stream()
            .filter(o -> o.getTechnicianId() != null && technicianToSalesman.containsKey(o.getTechnicianId()))
            .collect(Collectors.groupingBy(o -> technicianToSalesman.get(o.getTechnicianId()), Collectors.summingInt(o -> 1)));
    }

    /**
     * 按业务员维度统计指定周期的道路救援订单数量。
     *
     * <p>道路救援订单通过 {@code technicianId} 关联技师，技师通过 {@code userId} 关联业务员。
     * 先查询门店内所有技师 ID 与业务员的映射，再统计关联的救援订单，按业务员分组计数。</p>
     */
    private Map<Long, Integer> countRescueOrdersBySalesman(Long storeId, List<Long> employeeUserIds,
                                                            EmployeeStatisticsRange range) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> technicianToSalesman = buildTechnicianToSalesmanMap(storeId, employeeUserIds);
        if (technicianToSalesman.isEmpty()) {
            return Collections.emptyMap();
        }
        LambdaQueryWrapper<DistRescueOrder> wrapper = new LambdaQueryWrapper<DistRescueOrder>()
            .in(DistRescueOrder::getTechnicianId, technicianToSalesman.keySet())
            .ge(range.startInclusive() != null, DistRescueOrder::getCreateTime, range.startInclusive())
            .lt(range.endExclusive() != null, DistRescueOrder::getCreateTime, range.endExclusive());
        List<DistRescueOrder> orders = rescueOrderMapper.selectList(wrapper);
        return orders.stream()
            .filter(o -> o.getTechnicianId() != null && technicianToSalesman.containsKey(o.getTechnicianId()))
            .collect(Collectors.groupingBy(o -> technicianToSalesman.get(o.getTechnicianId()), Collectors.summingInt(o -> 1)));
    }

    /**
     * 构建门店内技师到业务员的映射。
     *
     * <p>查询门店内所有未停用的用户，再查询这些用户对应的技师档案，返回技师 ID 到业务员 ID 的映射。</p>
     */
    private Map<Long, Long> buildTechnicianToSalesmanMap(Long storeId, List<Long> employeeUserIds) {
        List<DistServiceTechnician> technicians = serviceTechnicianMapper.selectList(new LambdaQueryWrapper<DistServiceTechnician>()
            .in(DistServiceTechnician::getUserId, employeeUserIds));
        return technicians.stream()
            .filter(t -> t.getId() != null && t.getUserId() != null)
            .collect(Collectors.toMap(DistServiceTechnician::getId, DistServiceTechnician::getUserId, (a, b) -> a));
    }

    private record EmployeeStatistics(
        Map<Long, List<CarOrder>> ordersByUser,
        Map<Long, Long> commissionByUser,
        Map<Long, Integer> referralCountByUser,
        Map<Long, Integer> accessoryCountByUser,
        Map<Long, Integer> afterSaleCountByUser,
        Map<Long, Integer> maintenanceCountByUser,
        Map<Long, Integer> rescueCountByUser
    ) { }
}
