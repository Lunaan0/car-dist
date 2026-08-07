package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistSalesLead;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.vo.AppWorkbenchVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.SalesLeadStatus;
import com.ruoyi.backend.mapper.DistSalesLeadMapper;
import com.ruoyi.backend.mapper.SalesmanAfterSaleMapper;
import com.ruoyi.backend.service.CarOrderInfoService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.utils.DateUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AppWorkbenchService {

    private static final String REFERRAL_STATUS_ORDERED = "ordered";
    private static final String REFERRAL_STATUS_DELIVERED = "delivered";
    private static final String REFERRAL_STATUS_COMPLETED = "completed";
    private static final String REFERRAL_STATUS_CANCELLED = "cancelled";

    private static final int DEFAULT_MONTHLY_PAYMENT_DAYS = 7;
    private static final int DEFAULT_MAINTENANCE_KM = 500;
    private static final int DEFAULT_INSURANCE_DAYS = 7;
    private static final int LATEST_ACTIVITY_LIMIT = 4;

    private static final DateTimeFormatter SAME_DAY_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DEFAULT_TIME_FORMATTER = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final IDistUserService distUserService;
    private final ICarOrderService carOrderService;
    private final CarOrderInfoService carOrderInfoService;
    private final DistReferralRecordService distReferralRecordService;
    private final IDistUserReminderSettingService distUserReminderSettingService;
    private final DistSalesLeadMapper salesLeadMapper;
    private final SalesmanAfterSaleMapper salesmanAfterSaleMapper;

    /**
     * 聚合多个订单域和推荐域数据，组装出工作台首页需要的概览、提醒、快捷入口和动态流。
     */
    public AppWorkbenchVO getWorkbench(Long distUserId) {
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            return null;
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime dayStart = now.toLocalDate().atStartOfDay();
        LocalDateTime nextDayStart = dayStart.plusDays(1);

        // 这些待办指标分散在不同业务域里，先统一取齐，再拼成首页概览。
        int pendingLeadCount = countPendingLeads(distUserId);
        int pendingCarOrderCount = countPendingCarOrders(distUserId);
        int afterSaleTodoCount = countPendingAfterSaleWorkOrders(distUserId);

        Long todayPerformanceCents = calculateTodayPerformanceCents(distUserId, dayStart, nextDayStart);

        ReminderContext reminderContext = buildReminderContext(distUserId);
        List<AppWorkbenchVO.ReminderCardVO> reminderCards = buildReminderCards(reminderContext);

        // 首页返回的是一个一次性读模型，尽量把前端需要的汇总值都在这里提前算好。
        return AppWorkbenchVO.builder()
            .refreshTime(now)
            .overview(AppWorkbenchVO.OverviewVO.builder()
                .todayPerformanceCents(todayPerformanceCents)
                .todayPerformanceText(formatCents(todayPerformanceCents))
                .targetPerformanceCents(null)
                .pendingLeadCount(pendingLeadCount)
                .pendingOrderCount(pendingCarOrderCount)
                .afterSaleTodoCount(afterSaleTodoCount)
                .build())
            .reminderSection(AppWorkbenchVO.ReminderSectionVO.builder()
                .totalCount(reminderCards.stream().mapToInt(card -> safeInt(card.getCount())).sum())
                .items(reminderCards)
                .build())
            .shortcuts(buildShortcuts(pendingLeadCount, pendingCarOrderCount))
            .latestActivities(buildLatestActivities(distUserId))
            .build();
    }

    private int countPendingLeads(Long distUserId) {
        // 工作台的“待跟进线索”应与业务员端线索列表使用同一数据源。
        // DistReferralRecord 属于老的推荐链路，不能代表当前门店给业务员分配的销售线索。
        return Math.toIntExact(salesLeadMapper.selectCount(new LambdaQueryWrapper<DistSalesLead>()
            .eq(DistSalesLead::getAssignedSalesmanId, distUserId)
            .in(DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)));
    }

    private int countPendingCarOrders(Long distUserId) {
        return Math.toIntExact(carOrderService.count(salesmanCarOrderScope(distUserId)
            .in(CarOrder::getOrderStatus, CarOrderStatus.PENDING, CarOrderStatus.PROCESSING)));
    }

    /**
     * 统计当前业务员成交车主尚未完成的维修、救援履约工单。
     *
     * <p>售后工单不以执行技师或门店当前归属判定，而使用车主与业务员的归属快照，
     * 与业务员端售后工单列表保持一致，避免调店后漏掉历史成交客户的待办。</p>
     */
    private int countPendingAfterSaleWorkOrders(Long distUserId) {
        return Math.toIntExact(salesmanAfterSaleMapper.countPendingWorkOrdersBySalesman(distUserId));
    }

    /**
     * 统计当前业务员在当天实际成交的购车订单金额。
     *
     * <p>业绩按 {@code orderPaidTime} 而不是 {@code createTime} 归属。订单可能在前几日创建，
     * 到当天才完成付款；若按创建时间统计，今天完成付款的订单会被遗漏，工作台会错误显示为 0。
     * 已取消订单不计入业绩，即使其历史上曾产生付款时间。</p>
     *
     * <p>配件、维保和救援订单目前只保存下单客户 ID，没有业务员或门店归属字段，不能按当前
     * 业务员 ID 查询，否则会把业务员自己的消费误算为销售业绩。</p>
     */
    private Long calculateTodayPerformanceCents(Long distUserId, LocalDateTime dayStart,
                                                LocalDateTime nextDayStart) {
        long totalCents = 0L;

        // 购车订单金额本身就是分，直接累加即可；orderPaidTime 非空保证不把待支付订单提前计入。
        List<CarOrder> todayCarOrders = carOrderService.list(salesmanCarOrderScope(distUserId)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .isNotNull(CarOrder::getOrderPaidTime)
            .ge(CarOrder::getOrderPaidTime, dayStart)
            .lt(CarOrder::getOrderPaidTime, nextDayStart));
        for (CarOrder order : safeList(todayCarOrders)) {
            LocalDateTime paidTime = order.getOrderPaidTime();
            // 保护内存数据和测试替身不绕过查询条件，避免把未付款或跨日订单计入今日业绩。
            if (paidTime == null || paidTime.isBefore(dayStart) || !paidTime.isBefore(nextDayStart)
                || CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
                continue;
            }
            totalCents += order.getTotalAmount() != null ? order.getTotalAmount() : 0L;
        }

        return totalCents;
    }

    /**
     * 读取用户提醒阈值，并扫描其跟进中的车辆订单，统计即将触发的月供、保养和保险提醒。
     */
    private ReminderContext buildReminderContext(Long distUserId) {
        DistUserReminderSetting setting = distUserReminderSettingService.getOne(new LambdaQueryWrapper<DistUserReminderSetting>()
            .eq(DistUserReminderSetting::getUserId, distUserId)
            .last("limit 1"));

        // 用户没配过提醒时也要有默认值，避免首页提醒卡完全失效。
        int monthlyDaysBefore = positiveOrDefault(setting != null ? setting.getMonthlyPaymentDaysBefore() : null, DEFAULT_MONTHLY_PAYMENT_DAYS);
        int maintenanceKmBefore = positiveOrDefault(setting != null ? setting.getMaintenanceKmBefore() : null, DEFAULT_MAINTENANCE_KM);
        int insuranceDaysBefore = positiveOrDefault(setting != null ? setting.getInsuranceDaysBefore() : null, DEFAULT_INSURANCE_DAYS);

        List<Long> trackedOrderIds = listTrackedCarOrderIds(distUserId);
        if (trackedOrderIds.isEmpty()) {
            return new ReminderContext(monthlyDaysBefore, maintenanceKmBefore, insuranceDaysBefore, 0, 0, 0);
        }

        List<CarOrderInfo> orderInfos = carOrderInfoService.list(new LambdaQueryWrapper<CarOrderInfo>()
            .in(CarOrderInfo::getOrderId, trackedOrderIds));

        LocalDate today = LocalDate.now();
        int monthlyPaymentCount = 0;
        int maintenanceCount = 0;
        int insuranceCount = 0;
        // 三类提醒共用同一批订单明细，一次扫描把所有计数都算出来。
        for (CarOrderInfo orderInfo : safeList(orderInfos)) {
            if (isMonthlyPaymentDueSoon(orderInfo, today, monthlyDaysBefore)) {
                monthlyPaymentCount++;
            }
            if (isMaintenanceDueSoon(orderInfo, maintenanceKmBefore)) {
                maintenanceCount++;
            }
            if (isInsuranceDueSoon(orderInfo, today, insuranceDaysBefore)) {
                insuranceCount++;
            }
        }
        return new ReminderContext(monthlyDaysBefore, maintenanceKmBefore, insuranceDaysBefore,
            monthlyPaymentCount, maintenanceCount, insuranceCount);
    }

    private List<Long> listTrackedCarOrderIds(Long distUserId) {
        List<CarOrder> trackedOrders = carOrderService.list(salesmanCarOrderScope(distUserId)
            .select(CarOrder::getId)
        );
        if (trackedOrders == null || trackedOrders.isEmpty()) {
            return Collections.emptyList();
        }
        return trackedOrders.stream()
            .map(CarOrder::getId)
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
    }

    private boolean isMonthlyPaymentDueSoon(CarOrderInfo orderInfo, LocalDate today, int daysBefore) {
        // 金融专员录入但尚未放款的方案会同步计划草稿；只有进入还款中才向 App 推送月供提醒。
        if (orderInfo.getRepaymentStatus() != null && !"repaying".equals(orderInfo.getRepaymentStatus())) {
            return false;
        }
        LocalDate nextPaymentDate = orderInfo.getNextPaymentDate();
        if (nextPaymentDate == null) {
            return false;
        }
        LocalDate latestDate = today.plusDays(daysBefore);
        return !nextPaymentDate.isBefore(today) && !nextPaymentDate.isAfter(latestDate);
    }

    private boolean isMaintenanceDueSoon(CarOrderInfo orderInfo, int kmBefore) {
        Integer remainingKm = orderInfo.getMaintenanceRemainingKm();
        return remainingKm != null && remainingKm <= kmBefore;
    }

    private boolean isInsuranceDueSoon(CarOrderInfo orderInfo, LocalDate today, int daysBefore) {
        LocalDate expiryDate = orderInfo.getInsuranceExpireDate();
        // 到期提醒按当前日期实时计算，不能依赖保单录入时写入的历史剩余天数。
        return expiryDate != null && !expiryDate.isAfter(today.plusDays(daysBefore));
    }

    private List<AppWorkbenchVO.ReminderCardVO> buildReminderCards(ReminderContext context) {
        List<AppWorkbenchVO.ReminderCardVO> items = new ArrayList<>();
        items.add(AppWorkbenchVO.ReminderCardVO.builder()
            .code("monthly_payment")
            .title("月供即将到期")
            .count(context.monthlyPaymentCount)
            .windowText(context.monthlyPaymentDaysBefore + "日内到期")
            .build());
        items.add(AppWorkbenchVO.ReminderCardVO.builder()
            .code("maintenance")
            .title("保养即将到期")
            .count(context.maintenanceCount)
            .windowText("剩余" + context.maintenanceKmBefore + "km内")
            .build());
        items.add(AppWorkbenchVO.ReminderCardVO.builder()
            .code("insurance")
            .title("年险即将到期")
            .count(context.insuranceCount)
            .windowText(context.insuranceDaysBefore + "日内到期")
            .build());
        return items;
    }

    /**
     * 构造工作台固定快捷入口，只动态替换角标数量，保证首页入口布局稳定。
     */
    private List<AppWorkbenchVO.ShortcutVO> buildShortcuts(int pendingLeadCount,
                                                           int pendingCarOrderCount) {
        List<AppWorkbenchVO.ShortcutVO> shortcuts = new ArrayList<>();
        shortcuts.add(AppWorkbenchVO.ShortcutVO.builder()
            .code("lead_manage")
            .title("线索管理")
            .subtitle("线索跟进")
            .badgeCount(pendingLeadCount)
            .build());
        shortcuts.add(AppWorkbenchVO.ShortcutVO.builder()
            .code("car_order")
            .title("购车订单")
            .subtitle("订单管理")
            .badgeCount(pendingCarOrderCount)
            .build());
        return shortcuts;
    }

    /**
     * 汇总不同业务域的最近动态，按时间倒序合并后截断到工作台展示上限。
     */
    private List<AppWorkbenchVO.ActivityVO> buildLatestActivities(Long distUserId) {
        List<AppWorkbenchVO.ActivityVO> activities = new ArrayList<>();
        // 每个业务域先各自产出统一结构的动态卡片，最后再做全局排序。
        activities.addAll(buildReferralActivities(distUserId));
        activities.addAll(buildCarOrderActivities(distUserId));

        activities.sort(Comparator.comparing(AppWorkbenchVO.ActivityVO::getActionTime,
            Comparator.nullsLast(Comparator.reverseOrder())));
        // 截断放在最后，确保不同来源的动态都能公平参与排序。
        if (activities.size() <= LATEST_ACTIVITY_LIMIT) {
            return activities;
        }
        return new ArrayList<>(activities.subList(0, LATEST_ACTIVITY_LIMIT));
    }

    private List<AppWorkbenchVO.ActivityVO> buildReferralActivities(Long distUserId) {
        List<DistReferralRecord> records = distReferralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, distUserId)
            .orderByDesc(DistReferralRecord::getId)
            .last("limit 5"));
        return mapActivities(records, record -> {
            LocalDateTime actionTime = firstNonNull(record.getPaidAt(), record.getDeliveryTime(), record.getOrderPaidTime(),
                record.getBindTime(), DateUtils.toLocalDateTime(record.getCreateTime()));
            return AppWorkbenchVO.ActivityVO.builder()
                .type("lead")
                .title(resolveReferralTitle(record.getStatus()))
                .subtitle(buildReferralSubtitle(record))
                .status(record.getStatus())
                .statusText(resolveReferralStatusText(record.getStatus()))
                .businessId(record.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build();
        });
    }

    /**
     * 加载最近购车订单。动态卡片仅返回业务事实，不再为了拼展示副标题额外查询订单详情表。
     */
    private List<AppWorkbenchVO.ActivityVO> buildCarOrderActivities(Long distUserId) {
        List<CarOrder> orders = carOrderService.list(salesmanCarOrderScope(distUserId)
            .orderByDesc(CarOrder::getId)
            .last("limit 5"));
        return mapActivities(orders, order -> {
            LocalDateTime actionTime = firstNonNull(order.getOrderPaidTime(), DateUtils.toLocalDateTime(order.getCreateTime()));
            return AppWorkbenchVO.ActivityVO.builder()
                .type("car_order")
                .title(resolveCarOrderTitle(order.getOrderStatus()))
                .subtitle(defaultText(order.getOrderNo(), "购车订单"))
                .status(order.getOrderStatus() != null ? order.getOrderStatus().getCode() : "")
                .statusText(order.getOrderStatus() != null ? order.getOrderStatus().getMessage() : "")
                .businessId(order.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build();
        });
    }

    private String resolveReferralTitle(String status) {
        if (REFERRAL_STATUS_ORDERED.equals(status)) {
            return "新线索已转订单";
        }
        if (REFERRAL_STATUS_DELIVERED.equals(status) || REFERRAL_STATUS_COMPLETED.equals(status)) {
            return "推荐客户已成交";
        }
        if (REFERRAL_STATUS_CANCELLED.equals(status)) {
            return "线索已取消";
        }
        return "新线索待跟进";
    }

    private String buildReferralSubtitle(DistReferralRecord record) {
        String name = defaultString(record.getRefereeName());
        String phone = defaultString(record.getRefereePhone());
        if (!name.isEmpty() && !phone.isEmpty()) {
            return name + " " + phone;
        }
        if (!name.isEmpty()) {
            return name;
        }
        return defaultText(record.getOrderNo(), record.getBusinessNo());
    }

    private String resolveReferralStatusText(String status) {
        if (REFERRAL_STATUS_ORDERED.equals(status)) {
            return "已下单";
        }
        if (REFERRAL_STATUS_DELIVERED.equals(status)) {
            return "已提车";
        }
        if (REFERRAL_STATUS_COMPLETED.equals(status)) {
            return "已完成";
        }
        if (REFERRAL_STATUS_CANCELLED.equals(status)) {
            return "已取消";
        }
        return "待跟进";
    }

    private String resolveCarOrderTitle(CarOrderStatus status) {
        if (status == null) {
            return "购车订单状态更新";
        }
        if (status == CarOrderStatus.PROCESSING) {
            return "购车订单处理中";
        }
        if (status == CarOrderStatus.COMPLETED) {
            return "购车订单已完成";
        }
        if (status == CarOrderStatus.CANCELED) {
            return "购车订单已取消";
        }
        return "新购车订单已创建";
    }

    private String formatActivityTime(LocalDateTime value) {
        if (value == null) {
            return "";
        }
        if (value.toLocalDate().equals(LocalDate.now())) {
            return value.format(SAME_DAY_TIME_FORMATTER);
        }
        return value.format(DEFAULT_TIME_FORMATTER);
    }

    private int positiveOrDefault(Integer value, int defaultValue) {
        return value != null && value > 0 ? value : defaultValue;
    }

    private int safeInt(Integer value) {
        return value != null ? value : 0;
    }

    private String formatCents(Long cents) {
        if (cents == null) {
            return "0.00";
        }
        // Spring Service is shared by concurrent requests; use immutable BigDecimal formatting instead of DecimalFormat.
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }

    /**
     * 订单归属同时覆盖下单时锁定的推荐人、当前车主归属和历史车主的直属推广业务员，
     * 兼容历史订单的车主字段回退规则。parent_id 是组织链关系，不能作为销售归属使用。
     */
    private LambdaQueryWrapper<CarOrder> salesmanCarOrderScope(Long distUserId) {
        String ownerSubquery = "SELECT owner_user_id FROM dist_owner_salesman_attribution"
            + " WHERE salesman_user_id = " + distUserId
            + " UNION SELECT id FROM dist_user WHERE referrer_id = " + distUserId;
        return new LambdaQueryWrapper<CarOrder>()
            .and(scope -> scope.eq(CarOrder::getReferrerUserId, distUserId)
                .or(ownerScope -> ownerScope.inSql(CarOrder::getCustomerUserId, ownerSubquery)
                    .or(fallback -> fallback.isNull(CarOrder::getCustomerUserId)
                        .inSql(CarOrder::getUserId, ownerSubquery))));
    }

    @SafeVarargs
    private final <T> T firstNonNull(T... values) {
        if (values == null) {
            return null;
        }
        for (T value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private String defaultText(String first, String second) {
        if (!defaultString(first).isEmpty()) {
            return first;
        }
        return defaultString(second);
    }

    private String defaultString(String value) {
        return value != null ? value.trim() : "";
    }

    private <T> List<T> safeList(List<T> list) {
        return list != null ? list : Collections.emptyList();
    }

    /**
     * 把可空源列表映射成动态卡片列表，顺手兜住空集合判断，减少调用方重复样板代码。
     */
    private <T> List<AppWorkbenchVO.ActivityVO> mapActivities(List<T> source,
                                                              Function<T, AppWorkbenchVO.ActivityVO> mapper) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }
        List<AppWorkbenchVO.ActivityVO> activities = new ArrayList<>(source.size());
        for (T item : source) {
            activities.add(mapper.apply(item));
        }
        return activities;
    }

    /**
     * 提醒区域使用的不可变快照，避免阈值和统计数量在多处参数间来回传递。
     */
    private static class ReminderContext {
        private final int monthlyPaymentDaysBefore;
        private final int maintenanceKmBefore;
        private final int insuranceDaysBefore;
        private final int monthlyPaymentCount;
        private final int maintenanceCount;
        private final int insuranceCount;

        private ReminderContext(int monthlyPaymentDaysBefore,
                                int maintenanceKmBefore,
                                int insuranceDaysBefore,
                                int monthlyPaymentCount,
                                int maintenanceCount,
                                int insuranceCount) {
            this.monthlyPaymentDaysBefore = monthlyPaymentDaysBefore;
            this.maintenanceKmBefore = maintenanceKmBefore;
            this.insuranceDaysBefore = insuranceDaysBefore;
            this.monthlyPaymentCount = monthlyPaymentCount;
            this.maintenanceCount = maintenanceCount;
            this.insuranceCount = insuranceCount;
        }
    }
}
