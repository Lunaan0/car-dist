package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistSalesLeadPlan;
import com.ruoyi.backend.entity.dto.AppStoreDetailUpdateDTO;
import com.ruoyi.backend.entity.vo.AppStoreDashboardVO;
import com.ruoyi.backend.entity.vo.AppStoreDetailVO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeOverviewVO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeVO;
import com.ruoyi.backend.entity.vo.AppStorePerformanceRankVO;
import com.ruoyi.backend.entity.vo.StoreNotificationPageVO;
import com.ruoyi.backend.entity.vo.StoreNotificationVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.SalesLeadPlanStatus;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistSalesLeadPlanMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.StoreNotificationMapper;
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
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private final DistReferralIncomeDetailService incomeDetailService;
    private final DistSalesLeadPlanMapper salesLeadPlanMapper;
    private final AppTokenService appTokenService;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistAfterSaleCaseMapper afterSaleCaseMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistServiceTechnicianMapper serviceTechnicianMapper;
    private final StoreNotificationMapper storeNotificationMapper;

    /**
     * 门店工作台首页数据，支持按周期（今日/昨日/本周/上月）查询。
     *
     * <p>period 取值：today（今日，默认）、yesterday（昨日）、week（本周，周一到今天）、month（上月）。
     * 概览数据按所选周期统计，趋势图始终展示近 7 天的每日订单量。</p>
     */
    public AppStoreDashboardVO getHome(Long managerUserId, String period) {
        StoreContext context = resolveStoreContext(managerUserId);
        LocalDate today = LocalDate.now();

        // 根据周期参数计算统计区间的起止日期
        PeriodRange range = resolvePeriodRange(today, period);
        Date rangeStart = atStartOfDay(range.start);
        Date rangeEnd = atStartOfDay(range.end.plusDays(1));

        // 趋势图固定展示近 7 天
        List<CarOrder> trendOrders = listStoreOrders(context.storeId, atStartOfDay(today.minusDays(6)), atStartOfDay(today.plusDays(1)));
        List<AppStoreDashboardVO.TrendItem> trends = buildTrendItems(today, trendOrders);

        // 统计周期内的订单数据
        List<CarOrder> periodOrders = listStoreOrders(context.storeId, rangeStart, rangeEnd);
        int dealCount = (int) periodOrders.stream().filter(order -> order.getOrderStatus() == CarOrderStatus.COMPLETED).count();
        long commissionCents = sumIncomeCents(listIncomeDetails(context.storeId, null, rangeStart, rangeEnd));
        int abnormalCount = (int) periodOrders.stream().filter(order -> order.getOrderStatus() == CarOrderStatus.PENDING).count();

        return AppStoreDashboardVO.builder()
            .storeId(context.storeId)
            .storeName(context.storeName)
            .periodLabel(range.label)
            .periodDate(range.dateDisplay)
            .overview(AppStoreDashboardVO.Overview.builder()
                .orderCount(periodOrders.size()).dealCount(dealCount).commissionCents(commissionCents)
                // 现有库没有独立的到店访客表，使用周期内产生订单的客户数作为可追溯的最小口径。
                .visitorCount((int) periodOrders.stream().map(CarOrder::getCustomerUserId).filter(Objects::nonNull).distinct().count())
                .referralDealCount((int) periodOrders.stream().filter(order -> order.getReferrerUserId() != null
                    && order.getOrderStatus() == CarOrderStatus.COMPLETED).count())
                .newCustomerCount((int) periodOrders.stream().map(CarOrder::getCustomerUserId).filter(Objects::nonNull).distinct().count()).build())
            .trends(trends)
            .todo(AppStoreDashboardVO.Todo.builder().abnormalOrderCount(abnormalCount)
                .pendingCustomerCount(0).pendingWorkOrderCount(0).pendingReconciliationCount(0).build())
            .build();
    }

    /**
     * 查询当前店长本人可见的工作台通知。
     *
     * <p>通知以接收人账号为边界，而非由客户端提供门店编号决定范围；先解析店长所属有效门店，
     * 可避免停用账号或停用门店继续读取工作台数据。</p>
     */
    public StoreNotificationPageVO listNotifications(Long managerUserId, Integer pageNum, Integer pageSize,
                                                      String category, String readStatus) {
        resolveStoreContext(managerUserId);
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        String normalizedStatus = normalizeNotificationReadStatus(readStatus);
        String normalizedCategory = normalizeNotificationCategory(category);
        long total = storeNotificationMapper.countNotifications(managerUserId, normalizedCategory, normalizedStatus);
        long offset = (long) (current - 1) * size;
        List<StoreNotificationVO> records = offset >= total ? Collections.emptyList()
            : storeNotificationMapper.selectNotificationPage(managerUserId, normalizedCategory, normalizedStatus, offset, size);
        return StoreNotificationPageVO.builder()
            .total(total)
            .pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current)
            .size(size)
            .unreadCount(storeNotificationMapper.countUnread(managerUserId, normalizedCategory))
            .records(records)
            .build();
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

    /** 标记当前店长本人可见的全部通知为已读。 */
    @Transactional(rollbackFor = Exception.class)
    public void markAllNotificationsRead(Long managerUserId) {
        resolveStoreContext(managerUserId);
        storeNotificationMapper.markAllRead(managerUserId);
    }

    /**
     * 返回当前店长绑定门店的可见资料。
     *
     * <p>门店设置页面仍获得未格式化的业务原始值，但通过专用 VO 排除推荐链、代理链、
     * 管理账号和审计字段，避免 App 接口直接暴露持久化实体。</p>
     */
    public AppStoreDetailVO getStoreDetail(Long managerUserId) {
        DistStore store = resolveStoreContext(managerUserId).store;
        return AppStoreDetailVO.builder()
            .storeName(store.getStoreName())
            .location(store.getLocation())
            .contractStatus(store.getContractStatus())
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

    /** 构建近 7 天趋势数据，按日分组统计订单量 */
    private List<AppStoreDashboardVO.TrendItem> buildTrendItems(LocalDate today, List<CarOrder> orders) {
        Map<LocalDate, Long> dailyOrderCounts = orders.stream()
            .filter(order -> order.getCreateTime() != null)
            .collect(Collectors.groupingBy(order -> order.getCreateTime().toInstant().atZone(ZONE_ID).toLocalDate(), Collectors.counting()));
        List<AppStoreDashboardVO.TrendItem> trends = new ArrayList<>();
        for (int offset = 6; offset >= 0; offset--) {
            LocalDate date = today.minusDays(offset);
            int count = Math.toIntExact(dailyOrderCounts.getOrDefault(date, 0L));
            trends.add(AppStoreDashboardVO.TrendItem.builder().date(date.format(DATE_FORMATTER)).orderCount(count).build());
        }
        return trends;
    }

    public List<AppStoreEmployeeVO> listEmployees(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        List<DistUser> employees = listEmployeesInStore(context.storeId, managerUserId);
        EmployeeStatistics statistics = loadEmployeeStatistics(context.storeId, employees);
        return employees.stream().map(employee -> buildEmployee(employee, statistics)).collect(Collectors.toList());
    }

    /**
     * 返回当前门店销售成员的基础资料。
     *
     * <p>成员管理不计算订单或佣金，但手机号仍需脱敏，且不能暴露用户实体中的组织链和账号内部字段。</p>
     */
    public List<AppStoreEmployeeVO> listStoreMembers(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        return listEmployeesInStore(context.storeId, managerUserId).stream()
            .map(this::toMemberVo)
            .collect(Collectors.toList());
    }

    /**
     * 同意已申请加入当前门店的业务员。
     *
     * <p>候选成员在注册时已锁定 storeId，但仍保持 pending，不能登录或参与员工统计。
     * 店长只能同意本门店的候选成员，避免通过枚举用户 ID 把其他门店人员转入当前门店。</p>
     */
    public void approvePendingEmployee(Long managerUserId, Long employeeUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        DistUser employee = distUserService.getById(employeeUserId);
        if (employee == null || employee.getRoleType() != DistUserRoleType.SALESMAN
            || !Objects.equals(context.storeId, employee.getStoreId())) {
            throw new ServiceException("待确认业务员不存在或不属于当前门店");
        }
        if (!"pending".equals(employee.getJobStatus())) {
            throw new ServiceException("该业务员不处于待确认状态");
        }
        employee.setJobStatus("active");
        employee.setIsStoreEmployee(true);
        employee.setStatus(false);
        if (!distUserService.updateById(employee)) {
            throw new ServiceException("同意业务员加入失败");
        }
    }

    /**
     * 拒绝申请加入当前门店的业务员。
     *
     * <p>拒绝后保留 {@code storeId}，以便保留申请门店这一业务归属；但该账号不会再作为门店人员展示，
     * 同时停用账号，避免通过已有登录态或其他登录入口继续使用业务员功能。</p>
     */
    public void rejectPendingEmployee(Long managerUserId, Long employeeUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        DistUser employee = distUserService.getById(employeeUserId);
        if (employee == null || employee.getRoleType() != DistUserRoleType.SALESMAN
            || !Objects.equals(context.storeId, employee.getStoreId())) {
            throw new ServiceException("待确认业务员不存在或不属于当前门店");
        }
        if (!"pending".equals(employee.getJobStatus())) {
            throw new ServiceException("该业务员不处于待确认状态");
        }
        employee.setJobStatus("rejected");
        employee.setIsStoreEmployee(false);
        employee.setStatus(true);
        if (!distUserService.updateById(employee)) {
            throw new ServiceException("拒绝业务员申请失败");
        }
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
        StoreContext context = resolveStoreContext(managerUserId);
        DistUser employee = distUserService.getById(employeeUserId);
        if (employee == null || !Objects.equals(context.storeId, employee.getStoreId())
            || employee.getRoleType() != DistUserRoleType.SALESMAN) {
            throw new ServiceException("人员不存在或不属于当前门店");
        }
        return buildEmployee(employee, loadEmployeeStatistics(context.storeId, Collections.singletonList(employee)));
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
            || member.getRoleType() != DistUserRoleType.SALESMAN) {
            throw new ServiceException("人员不存在或不属于当前门店");
        }
        return toMemberVo(member);
    }

    /**
     * 成员管理只需要基础身份资料，不应向 App 下发用户实体中的组织链、账号和敏感字段。
     */
    private AppStoreEmployeeVO toMemberVo(DistUser member) {
        return AppStoreEmployeeVO.builder()
            .userId(member.getId())
            .name(resolveName(member))
            .phone(maskPhone(member.getPhone()))
            .avatar(member.getAvatar())
            .jobTitle(resolveJobTitle(member))
            .jobStatus(resolveJobStatus(member))
            .pendingApproval("pending".equals(member.getJobStatus()))
            .build();
    }

    /**
     * 查询门店本月人员业绩排名 TOP5。
     *
     * <p>统计口径：查询当前门店本月状态为 COMPLETED 的购车订单，按订单锁定时的推广归属
     * {@code referrerUserId} 分组，统计每人的成交订单数和成交总金额，按成交订单数降序取前5名。
     * 金额统一使用分返回，姓名优先取真实姓名，其次取用户名。</p>
     */
    public List<AppStorePerformanceRankVO> getPerformanceRank(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        LocalDate today = LocalDate.now();
        Date monthStart = atStartOfDay(today.withDayOfMonth(1));

        // 查询门店本月已完成（COMPLETED）的购车订单
        List<CarOrder> completedOrders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, context.storeId)
            .eq(CarOrder::getOrderStatus, CarOrderStatus.COMPLETED)
            .ge(CarOrder::getCreateTime, monthStart));

        if (completedOrders.isEmpty()) {
            return Collections.emptyList();
        }

        // 按 referrerUserId 分组，统计每人的成交订单数和成交总金额
        Map<Long, Long> dealCountByUser = completedOrders.stream()
            .filter(order -> order.getReferrerUserId() != null)
            .collect(Collectors.groupingBy(CarOrder::getReferrerUserId, Collectors.counting()));

        Map<Long, Long> amountByUser = completedOrders.stream()
            .filter(order -> order.getReferrerUserId() != null)
            .collect(Collectors.groupingBy(CarOrder::getReferrerUserId,
                Collectors.summingLong(order -> order.getTotalAmount() == null ? 0L : order.getTotalAmount())));

        // 批量查询涉及的业务员信息，避免在循环中逐个查询
        List<Long> userIds = new ArrayList<>(dealCountByUser.keySet());
        Map<Long, DistUser> userMap = distUserService.listByIds(userIds).stream()
            .collect(Collectors.toMap(DistUser::getId, u -> u, (a, b) -> a));

        // 按成交订单数降序排序，取前5名
        return dealCountByUser.entrySet().stream()
            .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
            .limit(5)
            .map(entry -> {
                Long userId = entry.getKey();
                DistUser user = userMap.get(userId);
                String name = user != null ? resolveName(user) : "未知人员";
                return AppStorePerformanceRankVO.builder()
                    .name(name)
                    .dealCount(Math.toIntExact(entry.getValue()))
                    .amountCents(amountByUser.getOrDefault(userId, 0L))
                    .build();
            })
            .collect(Collectors.toList());
    }

    private EmployeeStatistics loadEmployeeStatistics(Long storeId, List<DistUser> employees) {
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        Date monthStartDate = atStartOfDay(monthStart);
        List<Long> employeeUserIds = employees.stream().map(DistUser::getId).filter(Objects::nonNull).collect(Collectors.toList());
        List<CarOrder> orders = listStoreEmployeeOrders(storeId, employeeUserIds, monthStartDate);
        // car_order.user_id 是下单人，不能作为业务员业绩归属；订单创建时锁定的 referrer_user_id 才是负责业务员。
        // 查询和分组都以该字段为准，避免同一门店内其他业务员的订单被展示到当前人员详情中。
        Map<Long, List<CarOrder>> ordersByUser = orders.stream().filter(order -> order.getReferrerUserId() != null)
            .collect(Collectors.groupingBy(CarOrder::getReferrerUserId));
        Map<Long, Long> commissionByUser = listIncomeDetails(storeId, null, monthStartDate, null).stream()
            .filter(item -> item.getUserId() != null)
            .collect(Collectors.groupingBy(DistReferralIncomeDetail::getUserId,
                Collectors.summingLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents())));

        // 按业务员个人维度统计本月服务类订单数量，避免返回整个门店的汇总数据。
        Map<Long, Integer> accessoryCountByUser = countAccessoryOrdersBySalesman(storeId, employeeUserIds, monthStartDate);
        Map<Long, Integer> afterSaleCountByUser = countAfterSaleCasesBySalesman(storeId, employeeUserIds, monthStartDate);
        Map<Long, Integer> maintenanceCountByUser = countMaintenanceOrdersBySalesman(storeId, employeeUserIds, monthStartDate);
        Map<Long, Integer> rescueCountByUser = countRescueOrdersBySalesman(storeId, employeeUserIds, monthStartDate);

        return new EmployeeStatistics(ordersByUser, commissionByUser,
            accessoryCountByUser, afterSaleCountByUser, maintenanceCountByUser, rescueCountByUser);
    }

    private AppStoreEmployeeVO buildEmployee(DistUser employee, EmployeeStatistics statistics) {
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
        return AppStoreEmployeeVO.builder().userId(employee.getId()).name(resolveName(employee))
            .phone(maskPhone(employee.getPhone())).avatar(employee.getAvatar()).jobTitle(resolveJobTitle(employee))
            .jobStatus(resolveJobStatus(employee)).pendingApproval("pending".equals(employee.getJobStatus()))
            .orderCount(orders.size()).dealCount(dealCount)
            .salesAmountCents(salesAmountCents).commissionCents(commissionCents)
            .accessoryOrderCount(accessoryCount).afterSaleOrderCount(afterSaleCount)
            .homeServiceCount(maintenanceCount).rescueOrderCount(rescueCount).build();
    }

    private StoreContext resolveStoreContext(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null) {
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
            case "system", "finance", "equity", "work" -> category;
            default -> throw new ServiceException("不支持的通知分类：" + category);
        };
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
        return distUserService.list(new LambdaQueryWrapper<DistUser>().eq(DistUser::getStoreId, storeId)
            .eq(DistUser::getRoleType, DistUserRoleType.SALESMAN).ne(DistUser::getId, managerUserId)
            // 旧员工数据的 jobStatus 允许为空，不能直接使用 ne，否则 SQL 的 NULL 比较会误过滤它们。
            .and(wrapper -> wrapper.isNull(DistUser::getJobStatus).or().ne(DistUser::getJobStatus, "rejected")));
    }

    private List<CarOrder> listStoreOrders(Long storeId, Date start, Date end) {
        LambdaQueryWrapper<CarOrder> wrapper = new LambdaQueryWrapper<CarOrder>().eq(CarOrder::getStoreId, storeId).ge(CarOrder::getCreateTime, start);
        if (end != null) wrapper.lt(CarOrder::getCreateTime, end);
        List<CarOrder> orders = carOrderService.list(wrapper);
        return orders == null ? Collections.emptyList() : orders;
    }

    /**
     * 查询门店内指定业务员本月归属的购车订单。
     *
     * <p>业务员详情页必须使用订单锁定时的推广归属 {@code referrerUserId}，而不是下单账号
     * {@code userId}。前者对应负责业务员，后者可能是客户或其他下单主体。</p>
     */
    private List<CarOrder> listStoreEmployeeOrders(Long storeId, List<Long> employeeUserIds, Date start) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<CarOrder> orders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, storeId)
            .in(CarOrder::getReferrerUserId, employeeUserIds)
            .ge(CarOrder::getCreateTime, start));
        return orders == null ? Collections.emptyList() : orders;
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
    private String resolveName(DistUser user) { return StringUtils.defaultIfBlank(user.getRealName(), StringUtils.defaultIfBlank(user.getUsername(), "未命名人员")); }
    private String resolveJobTitle(DistUser user) { return "销售顾问"; }
    private String resolveJobStatus(DistUser user) {
        if ("pending".equals(user.getJobStatus())) return "待确认";
        return Boolean.TRUE.equals(user.getStatus()) || "left".equals(user.getJobStatus()) ? "离职" : "在职";
    }
    private boolean isActiveEmployee(DistUser user) { return !Boolean.TRUE.equals(user.getStatus()) && (StringUtils.isBlank(user.getJobStatus()) || "active".equals(user.getJobStatus())); }
    private String maskPhone(String phone) { return StringUtils.length(phone) == 11 ? phone.substring(0, 3) + "****" + phone.substring(7) : ""; }

    private record StoreContext(Long storeId, String storeName, DistStore store) { }

    /**
     * 按业务员维度统计本月配件订单数量。
     *
     * <p>配件订单通过 {@code salesmanId} 直接归属业务员，查询时限定门店和本月起始时间，
     * 排除已取消订单，按业务员分组计数。</p>
     */
    private Map<Long, Integer> countAccessoryOrdersBySalesman(Long storeId, List<Long> employeeUserIds, Date monthStart) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DistAccessoryOrder> orders = accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getStoreId, storeId)
            .in(DistAccessoryOrder::getSalesmanId, employeeUserIds)
            .ge(DistAccessoryOrder::getCreateTime, monthStart)
            .ne(DistAccessoryOrder::getOrderStatus, 4));
        return orders.stream().filter(order -> order.getSalesmanId() != null)
            .collect(Collectors.groupingBy(DistAccessoryOrder::getSalesmanId, Collectors.summingInt(o -> 1)));
    }

    /**
     * 按业务员维度统计本月售后工单数量。
     *
     * <p>售后工单通过 {@code carOrderId} 关联购车订单，再通过购车订单的 {@code referrerUserId} 归属业务员。
     * 先查询门店内本月所有购车订单 ID，再统计关联的售后工单，按业务员分组计数。</p>
     */
    private Map<Long, Integer> countAfterSaleCasesBySalesman(Long storeId, List<Long> employeeUserIds, Date monthStart) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CarOrder> carOrders = listStoreEmployeeOrders(storeId, employeeUserIds, monthStart);
        if (carOrders.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> carOrderIds = carOrders.stream().map(CarOrder::getId).filter(Objects::nonNull).collect(Collectors.toList());
        List<DistAfterSaleCase> cases = afterSaleCaseMapper.selectList(new LambdaQueryWrapper<DistAfterSaleCase>()
            .in(DistAfterSaleCase::getCarOrderId, carOrderIds));
        Map<Long, Long> carOrderToSalesman = carOrders.stream()
            .filter(order -> order.getId() != null && order.getReferrerUserId() != null)
            .collect(Collectors.toMap(CarOrder::getId, CarOrder::getReferrerUserId, (a, b) -> a));
        return cases.stream()
            .filter(c -> c.getCarOrderId() != null && carOrderToSalesman.containsKey(c.getCarOrderId()))
            .collect(Collectors.groupingBy(c -> carOrderToSalesman.get(c.getCarOrderId()), Collectors.summingInt(c -> 1)));
    }

    /**
     * 按业务员维度统计本月上门维保订单数量。
     *
     * <p>上门维保订单通过 {@code technicianId} 关联技师，技师通过 {@code userId} 关联业务员。
     * 先查询门店内所有技师 ID 与业务员的映射，再统计关联的维保订单，按业务员分组计数。</p>
     */
    private Map<Long, Integer> countMaintenanceOrdersBySalesman(Long storeId, List<Long> employeeUserIds, Date monthStart) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> technicianToSalesman = buildTechnicianToSalesmanMap(storeId, employeeUserIds);
        if (technicianToSalesman.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DistMaintenanceOrder> orders = maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .in(DistMaintenanceOrder::getTechnicianId, technicianToSalesman.keySet())
            .ge(DistMaintenanceOrder::getCreateTime, monthStart));
        return orders.stream()
            .filter(o -> o.getTechnicianId() != null && technicianToSalesman.containsKey(o.getTechnicianId()))
            .collect(Collectors.groupingBy(o -> technicianToSalesman.get(o.getTechnicianId()), Collectors.summingInt(o -> 1)));
    }

    /**
     * 按业务员维度统计本月道路救援订单数量。
     *
     * <p>道路救援订单通过 {@code technicianId} 关联技师，技师通过 {@code userId} 关联业务员。
     * 先查询门店内所有技师 ID 与业务员的映射，再统计关联的救援订单，按业务员分组计数。</p>
     */
    private Map<Long, Integer> countRescueOrdersBySalesman(Long storeId, List<Long> employeeUserIds, Date monthStart) {
        if (employeeUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> technicianToSalesman = buildTechnicianToSalesmanMap(storeId, employeeUserIds);
        if (technicianToSalesman.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DistRescueOrder> orders = rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
            .in(DistRescueOrder::getTechnicianId, technicianToSalesman.keySet())
            .ge(DistRescueOrder::getCreateTime, monthStart));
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
        Map<Long, Integer> accessoryCountByUser,
        Map<Long, Integer> afterSaleCountByUser,
        Map<Long, Integer> maintenanceCountByUser,
        Map<Long, Integer> rescueCountByUser
    ) { }
}
