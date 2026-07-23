package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistSalesLeadPlan;
import com.ruoyi.backend.entity.vo.AppStoreDashboardVO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeOverviewVO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.SalesLeadPlanStatus;
import com.ruoyi.backend.mapper.DistSalesLeadPlanMapper;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.AppStoreDashboardService;
import com.ruoyi.backend.service.DistReferralIncomeDetailService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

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
public class AppStoreDashboardServiceImpl implements AppStoreDashboardService {

    private static final ZoneId ZONE_ID = ZoneId.systemDefault();
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("MM-dd");

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final ICarOrderService carOrderService;
    private final DistReferralIncomeDetailService incomeDetailService;
    private final DistSalesLeadPlanMapper salesLeadPlanMapper;
    private final AppTokenService appTokenService;

    @Override
    public AppStoreDashboardVO getHome(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        LocalDate today = LocalDate.now();
        List<CarOrder> recentOrders = listStoreOrders(context.storeId, atStartOfDay(today.minusDays(6)), atStartOfDay(today.plusDays(1)));
        List<CarOrder> todayOrders = recentOrders.stream().filter(order -> isCreatedOn(order, today)).collect(Collectors.toList());

        List<AppStoreDashboardVO.TrendItem> trends = new ArrayList<>();
        Map<LocalDate, Long> dailyOrderCounts = recentOrders.stream()
            .filter(order -> order.getCreateTime() != null)
            .collect(Collectors.groupingBy(order -> order.getCreateTime().toInstant().atZone(ZONE_ID).toLocalDate(), Collectors.counting()));
        for (int offset = 6; offset >= 0; offset--) {
            LocalDate date = today.minusDays(offset);
            int count = Math.toIntExact(dailyOrderCounts.getOrDefault(date, 0L));
            trends.add(AppStoreDashboardVO.TrendItem.builder().date(date.format(DATE_FORMATTER)).orderCount(count).build());
        }

        int dealCount = (int) todayOrders.stream().filter(order -> order.getOrderStatus() == CarOrderStatus.COMPLETED).count();
        long commissionCents = sumIncomeCents(listIncomeDetails(context.storeId, null, atStartOfDay(today), atStartOfDay(today.plusDays(1))));
        int abnormalCount = (int) todayOrders.stream().filter(order -> order.getOrderStatus() == CarOrderStatus.PENDING).count();
        return AppStoreDashboardVO.builder()
            .storeId(context.storeId)
            .storeName(context.storeName)
            .overview(AppStoreDashboardVO.Overview.builder()
                .orderCount(todayOrders.size()).dealCount(dealCount).commissionCents(commissionCents)
                // 现有库没有独立的到店访客表，使用当天产生订单的客户数作为可追溯的最小口径。
                .visitorCount((int) todayOrders.stream().map(CarOrder::getCustomerUserId).filter(Objects::nonNull).distinct().count())
                .referralDealCount((int) todayOrders.stream().filter(order -> order.getReferrerUserId() != null
                    && order.getOrderStatus() == CarOrderStatus.COMPLETED).count())
                .newCustomerCount((int) todayOrders.stream().map(CarOrder::getCustomerUserId).filter(Objects::nonNull).distinct().count()).build())
            .trends(trends)
            .todo(AppStoreDashboardVO.Todo.builder().abnormalOrderCount(abnormalCount)
                .pendingCustomerCount(0).pendingWorkOrderCount(0).pendingReconciliationCount(0).build())
            .build();
    }

    @Override
    public List<AppStoreEmployeeVO> listEmployees(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        List<DistUser> employees = listEmployeesInStore(context.storeId, managerUserId);
        EmployeeStatistics statistics = loadEmployeeStatistics(context.storeId, employees);
        return employees.stream().map(employee -> buildEmployee(employee, statistics)).collect(Collectors.toList());
    }

    @Override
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

    @Override
    public AppStoreEmployeeVO getEmployee(Long managerUserId, Long employeeUserId) {
        StoreContext context = resolveStoreContext(managerUserId);
        DistUser employee = distUserService.getById(employeeUserId);
        if (employee == null || !Objects.equals(context.storeId, employee.getStoreId())
            || employee.getRoleType() != DistUserRoleType.SALESMAN) {
            throw new ServiceException("人员不存在或不属于当前门店");
        }
        return buildEmployee(employee, loadEmployeeStatistics(context.storeId, Collections.singletonList(employee)));
    }

    private EmployeeStatistics loadEmployeeStatistics(Long storeId, List<DistUser> employees) {
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        List<CarOrder> orders = listStoreOrders(storeId, atStartOfDay(monthStart), null);
        Map<Long, List<CarOrder>> ordersByUser = orders.stream().filter(order -> order.getUserId() != null)
            .collect(Collectors.groupingBy(CarOrder::getUserId));
        Map<Long, Long> commissionByUser = listIncomeDetails(storeId, null, atStartOfDay(monthStart), null).stream()
            .filter(item -> item.getUserId() != null)
            .collect(Collectors.groupingBy(DistReferralIncomeDetail::getUserId,
                Collectors.summingLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents())));
        return new EmployeeStatistics(ordersByUser, commissionByUser);
    }

    private AppStoreEmployeeVO buildEmployee(DistUser employee, EmployeeStatistics statistics) {
        List<CarOrder> orders = statistics.ordersByUser.getOrDefault(employee.getId(), Collections.emptyList());
        int dealCount = (int) orders.stream().filter(order -> order.getOrderStatus() == CarOrderStatus.COMPLETED).count();
        long salesAmountCents = orders.stream().filter(order -> order.getOrderStatus() != CarOrderStatus.CANCELED)
            .map(CarOrder::getTotalAmount).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        long commissionCents = statistics.commissionByUser.getOrDefault(employee.getId(), 0L);
        return AppStoreEmployeeVO.builder().userId(employee.getId()).name(resolveName(employee))
            .phone(maskPhone(employee.getPhone())).avatar(employee.getAvatar()).jobTitle(resolveJobTitle(employee))
            .jobStatus(resolveJobStatus(employee)).orderCount(orders.size()).dealCount(dealCount)
            .salesAmountCents(salesAmountCents).commissionCents(commissionCents)
            // 现有门店人员与服务类订单的归属字段尚未统一，先稳定返回零值，前端无需为缺字段分支。
            .accessoryOrderCount(0).afterSaleOrderCount(0).homeServiceCount(0).rescueOrderCount(0).build();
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
        return new StoreContext(store.getId(), StringUtils.defaultIfBlank(store.getStoreName(), "未命名门店"));
    }

    private List<DistUser> listEmployeesInStore(Long storeId, Long managerUserId) {
        return distUserService.list(new LambdaQueryWrapper<DistUser>().eq(DistUser::getStoreId, storeId)
            .eq(DistUser::getRoleType, DistUserRoleType.SALESMAN).ne(DistUser::getId, managerUserId));
    }

    private List<CarOrder> listStoreOrders(Long storeId, Date start, Date end) {
        LambdaQueryWrapper<CarOrder> wrapper = new LambdaQueryWrapper<CarOrder>().eq(CarOrder::getStoreId, storeId).ge(CarOrder::getCreateTime, start);
        if (end != null) wrapper.lt(CarOrder::getCreateTime, end);
        List<CarOrder> orders = carOrderService.list(wrapper);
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

    private boolean isCreatedOn(CarOrder order, LocalDate date) {
        return order.getCreateTime() != null && date.equals(order.getCreateTime().toInstant().atZone(ZONE_ID).toLocalDate());
    }

    private Date atStartOfDay(LocalDate date) { return Date.from(date.atStartOfDay(ZONE_ID).toInstant()); }
    private String resolveName(DistUser user) { return StringUtils.defaultIfBlank(user.getRealName(), StringUtils.defaultIfBlank(user.getUsername(), "未命名人员")); }
    private String resolveJobTitle(DistUser user) { return "销售顾问"; }
    private String resolveJobStatus(DistUser user) { return Boolean.TRUE.equals(user.getStatus()) || "left".equals(user.getJobStatus()) ? "离职" : "在职"; }
    private boolean isActiveEmployee(DistUser user) { return !Boolean.TRUE.equals(user.getStatus()) && (StringUtils.isBlank(user.getJobStatus()) || "active".equals(user.getJobStatus())); }
    private String maskPhone(String phone) { return StringUtils.length(phone) == 11 ? phone.substring(0, 3) + "****" + phone.substring(7) : ""; }

    private record StoreContext(Long storeId, String storeName) { }

    private record EmployeeStatistics(Map<Long, List<CarOrder>> ordersByUser, Map<Long, Long> commissionByUser) { }
}
