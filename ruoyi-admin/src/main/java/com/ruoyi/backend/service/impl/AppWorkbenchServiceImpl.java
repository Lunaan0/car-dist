package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.vo.AppWorkbenchVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.service.AppWorkbenchService;
import com.ruoyi.backend.service.ICarOrderInfoService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.IDistAccessoryOrderService;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistReferralRecordService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AppWorkbenchServiceImpl implements AppWorkbenchService {

    private static final String REFERRAL_STATUS_PENDING = "pending";
    private static final String REFERRAL_STATUS_ORDERED = "ordered";
    private static final String REFERRAL_STATUS_DELIVERED = "delivered";
    private static final String REFERRAL_STATUS_COMPLETED = "completed";
    private static final String REFERRAL_STATUS_CANCELLED = "cancelled";

    private static final int DEFAULT_MONTHLY_PAYMENT_DAYS = 7;
    private static final int DEFAULT_MAINTENANCE_KM = 500;
    private static final int DEFAULT_INSURANCE_DAYS = 7;
    private static final int LATEST_ACTIVITY_LIMIT = 4;

    private static final DecimalFormat AMOUNT_FORMAT = new DecimalFormat("0.00");
    private static final DateTimeFormatter SAME_DAY_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DEFAULT_TIME_FORMATTER = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final IDistUserService distUserService;
    private final ICarOrderService carOrderService;
    private final ICarOrderInfoService carOrderInfoService;
    private final IDistReferralRecordService distReferralRecordService;
    private final IDistAccessoryOrderService distAccessoryOrderService;
    private final IDistMaintenanceOrderService distMaintenanceOrderService;
    private final IDistRescueOrderService distRescueOrderService;
    private final IDistUserReminderSettingService distUserReminderSettingService;

    /**
     * 聚合多个订单域和推荐域数据，组装出工作台首页需要的概览、提醒、快捷入口和动态流。
     */
    @Override
    public AppWorkbenchVO getWorkbench(Long distUserId) {
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            return null;
        }

        LocalDateTime now = LocalDateTime.now();
        Date dayStart = toDate(now.toLocalDate().atStartOfDay());
        Date nextDayStart = toDate(now.toLocalDate().plusDays(1).atStartOfDay());

        // 这些待办指标分散在不同业务域里，先统一取齐，再拼成首页概览。
        int pendingLeadCount = countPendingLeads(distUserId);
        int pendingCarOrderCount = countPendingCarOrders(distUserId);
        int pendingAccessoryOrderCount = countPendingAccessoryOrders(distUserId);
        int pendingMaintenanceCount = countPendingMaintenanceOrders(distUserId);
        int pendingRescueCount = countPendingRescueOrders(distUserId);

        Long todayPerformanceCents = calculateTodayPerformanceCents(distUserId, dayStart, nextDayStart);
        int pendingOrderCount = pendingCarOrderCount + pendingAccessoryOrderCount;
        int afterSaleTodoCount = pendingMaintenanceCount + pendingRescueCount;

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
                .pendingOrderCount(pendingOrderCount)
                .afterSaleTodoCount(afterSaleTodoCount)
                .build())
            .reminderSection(AppWorkbenchVO.ReminderSectionVO.builder()
                .totalCount(reminderCards.stream().mapToInt(card -> safeInt(card.getCount())).sum())
                .items(reminderCards)
                .build())
            .shortcuts(buildShortcuts(pendingLeadCount, pendingCarOrderCount, pendingAccessoryOrderCount, afterSaleTodoCount))
            .latestActivities(buildLatestActivities(distUserId))
            .build();
    }

    private int countPendingLeads(Long distUserId) {
        return Math.toIntExact(distReferralRecordService.count(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, distUserId)
            .eq(DistReferralRecord::getStatus, REFERRAL_STATUS_PENDING)));
    }

    private int countPendingCarOrders(Long distUserId) {
        return Math.toIntExact(carOrderService.count(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getReferrerUserId, distUserId)
            .in(CarOrder::getOrderStatus, CarOrderStatus.PENDING, CarOrderStatus.PROCESSING)));
    }

    private int countPendingAccessoryOrders(Long distUserId) {
        return Math.toIntExact(distAccessoryOrderService.countPendingByUserId(distUserId));
    }

    private int countPendingMaintenanceOrders(Long distUserId) {
        return Math.toIntExact(distMaintenanceOrderService.countPendingByUserId(distUserId));
    }

    private int countPendingRescueOrders(Long distUserId) {
        return Math.toIntExact(distRescueOrderService.countPendingByUserId(distUserId));
    }

    /**
     * 统计今日业绩：覆盖购车、精品、保养和救援订单，并按各域自己的取消规则剔除无效金额。
     */
    private Long calculateTodayPerformanceCents(Long distUserId, Date dayStart, Date nextDayStart) {
        long totalCents = 0L;

        // 购车订单金额本身就是分，直接累加即可。
        List<CarOrder> todayCarOrders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getReferrerUserId, distUserId)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .ge(CarOrder::getCreateTime, dayStart)
            .lt(CarOrder::getCreateTime, nextDayStart));
        for (CarOrder order : safeList(todayCarOrders)) {
            totalCents += order.getTotalAmount() != null ? order.getTotalAmount() : 0L;
        }

        // 其余订单域金额字段是元，统一复用公共 helper 转成分并过滤取消状态。
        List<DistAccessoryOrder> todayAccessoryOrders = distAccessoryOrderService.list(new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getUserId, distUserId)
            .ge(DistAccessoryOrder::getCreateTime, dayStart)
            .lt(DistAccessoryOrder::getCreateTime, nextDayStart));
        totalCents += sumValidOrderAmountCents(todayAccessoryOrders,
            order -> distAccessoryOrderService.isCancelledStatus(order.getOrderStatus()),
            DistAccessoryOrder::getPayAmount);

        List<DistMaintenanceOrder> todayMaintenanceOrders = distMaintenanceOrderService.list(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .ge(DistMaintenanceOrder::getCreateTime, dayStart)
            .lt(DistMaintenanceOrder::getCreateTime, nextDayStart));
        totalCents += sumValidOrderAmountCents(todayMaintenanceOrders,
            order -> distMaintenanceOrderService.isCancelledStatus(order.getOrderStatus()),
            DistMaintenanceOrder::getTotalAmount);

        List<DistRescueOrder> todayRescueOrders = distRescueOrderService.list(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getUserId, distUserId)
            .ge(DistRescueOrder::getCreateTime, dayStart)
            .lt(DistRescueOrder::getCreateTime, nextDayStart));
        totalCents += sumValidOrderAmountCents(todayRescueOrders,
            order -> distRescueOrderService.isCancelledStatus(order.getOrderStatus()),
            DistRescueOrder::getTotalAmount);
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
        List<CarOrder> trackedOrders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getId)
            .eq(CarOrder::getReferrerUserId, distUserId));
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
                                                           int pendingCarOrderCount,
                                                           int pendingAccessoryOrderCount,
                                                           int afterSaleTodoCount) {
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
        shortcuts.add(AppWorkbenchVO.ShortcutVO.builder()
            .code("accessory_order")
            .title("配件订单")
            .subtitle("配件管理")
            .badgeCount(pendingAccessoryOrderCount)
            .build());
        shortcuts.add(AppWorkbenchVO.ShortcutVO.builder()
            .code("after_sale")
            .title("售后工单")
            .subtitle("工单处理")
            .badgeCount(afterSaleTodoCount)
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
        activities.addAll(buildAccessoryActivities(distUserId));
        activities.addAll(buildMaintenanceActivities(distUserId));
        activities.addAll(buildRescueActivities(distUserId));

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
                record.getBindTime(), toLocalDateTime(record.getCreateTime()));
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
     * 加载最近购车订单及其详情，动态卡片既能展示状态，也能带上客户上下文信息。
     */
    private List<AppWorkbenchVO.ActivityVO> buildCarOrderActivities(Long distUserId) {
        List<CarOrder> orders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getReferrerUserId, distUserId)
            .orderByDesc(CarOrder::getId)
            .last("limit 5"));
        if (orders == null || orders.isEmpty()) {
            return Collections.emptyList();
        }

        // 先批量捞出订单详情，避免组装每张动态卡时再逐条查一次详情表。
        Set<Long> orderIds = orders.stream().map(CarOrder::getId).filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, CarOrderInfo> orderInfoMap = new HashMap<>();
        if (!orderIds.isEmpty()) {
            List<CarOrderInfo> infos = carOrderInfoService.list(new LambdaQueryWrapper<CarOrderInfo>()
                .in(CarOrderInfo::getOrderId, orderIds));
            for (CarOrderInfo info : safeList(infos)) {
                orderInfoMap.put(info.getOrderId(), info);
            }
        }

        return mapActivities(orders, order -> {
            CarOrderInfo orderInfo = orderInfoMap.get(order.getId());
            LocalDateTime actionTime = firstNonNull(order.getOrderPaidTime(), toLocalDateTime(order.getCreateTime()));
            return AppWorkbenchVO.ActivityVO.builder()
                .type("car_order")
                .title(resolveCarOrderTitle(order.getOrderStatus()))
                .subtitle(buildCarOrderSubtitle(order, orderInfo))
                .status(order.getOrderStatus() != null ? order.getOrderStatus().getCode() : "")
                .statusText(order.getOrderStatus() != null ? order.getOrderStatus().getMessage() : "")
                .businessId(order.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build();
        });
    }

    private List<AppWorkbenchVO.ActivityVO> buildAccessoryActivities(Long distUserId) {
        List<DistAccessoryOrder> orders = distAccessoryOrderService.list(new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getUserId, distUserId)
            .orderByDesc(DistAccessoryOrder::getId)
            .last("limit 5"));
        return mapActivities(orders, order -> {
            LocalDateTime actionTime = toLocalDateTime(order.getCreateTime());
            return AppWorkbenchVO.ActivityVO.builder()
                .type("accessory_order")
                .title("配件订单" + distAccessoryOrderService.resolveStatusText(order.getOrderStatus()))
                .subtitle(defaultText(order.getReceiverName(), order.getOrderNo()))
                .status(order.getOrderStatus() != null ? String.valueOf(order.getOrderStatus()) : "")
                .statusText(distAccessoryOrderService.resolveStatusText(order.getOrderStatus()))
                .businessId(order.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build();
        });
    }

    private List<AppWorkbenchVO.ActivityVO> buildMaintenanceActivities(Long distUserId) {
        List<DistMaintenanceOrder> orders = distMaintenanceOrderService.list(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .orderByDesc(DistMaintenanceOrder::getId)
            .last("limit 5"));
        return mapActivities(orders, order -> {
            LocalDateTime actionTime = toLocalDateTime(order.getCreateTime());
            return AppWorkbenchVO.ActivityVO.builder()
                .type("maintenance_order")
                .title("售后工单" + distMaintenanceOrderService.resolveStatusText(order.getOrderStatus()))
                .subtitle(buildMaintenanceSubtitle(order))
                .status(order.getOrderStatus())
                .statusText(distMaintenanceOrderService.resolveStatusText(order.getOrderStatus()))
                .businessId(order.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build();
        });
    }

    private List<AppWorkbenchVO.ActivityVO> buildRescueActivities(Long distUserId) {
        List<DistRescueOrder> orders = distRescueOrderService.list(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getUserId, distUserId)
            .orderByDesc(DistRescueOrder::getId)
            .last("limit 5"));
        return mapActivities(orders, order -> {
            LocalDateTime actionTime = firstNonNull(order.getFinishTime(), toLocalDateTime(order.getCreateTime()));
            return AppWorkbenchVO.ActivityVO.builder()
                .type("rescue_order")
                .title("救援工单" + distRescueOrderService.resolveStatusText(order.getOrderStatus()))
                .subtitle(buildRescueSubtitle(order))
                .status(order.getOrderStatus())
                .statusText(distRescueOrderService.resolveStatusText(order.getOrderStatus()))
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

    private String buildCarOrderSubtitle(CarOrder order, CarOrderInfo orderInfo) {
        return defaultText(order.getOrderNo(), "购车订单");
    }

    private String buildMaintenanceSubtitle(DistMaintenanceOrder order) {
        String dateText = order.getAppointmentDate() != null ? order.getAppointmentDate().toString() : "";
        if (!defaultString(order.getContactName()).isEmpty() && !dateText.isEmpty()) {
            return order.getContactName() + " " + dateText;
        }
        return defaultText(order.getOrderNo(), "保养订单");
    }

    private String buildRescueSubtitle(DistRescueOrder order) {
        if (!defaultString(order.getContactName()).isEmpty() && !defaultString(order.getFullAddress()).isEmpty()) {
            return order.getContactName() + " " + order.getFullAddress();
        }
        return defaultText(order.getOrderNo(), "救援订单");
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

    /**
     * 通用金额汇总工具：不同订单域只要提供取消判断和金额提取方式，就能复用同一套累计逻辑。
     */
    private <T> long sumValidOrderAmountCents(List<T> orders, Predicate<T> cancelledPredicate,
                                              Function<T, BigDecimal> amountExtractor) {
        long totalCents = 0L;
        for (T order : safeList(orders)) {
            // 取消单不计入业绩，直接跳过，剩下的金额统一转成分后累加。
            if (cancelledPredicate.test(order)) {
                continue;
            }
            totalCents += yuanToCents(amountExtractor.apply(order));
        }
        return totalCents;
    }

    private long yuanToCents(BigDecimal amount) {
        if (amount == null) {
            return 0L;
        }
        return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private String formatCents(Long cents) {
        if (cents == null) {
            return "0.00";
        }
        return AMOUNT_FORMAT.format(BigDecimal.valueOf(cents).movePointLeft(2));
    }

    private LocalDateTime toLocalDateTime(Date value) {
        if (value == null) {
            return null;
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(value.getTime()), ZoneId.systemDefault());
    }

    private Date toDate(LocalDateTime value) {
        return Date.from(value.atZone(ZoneId.systemDefault()).toInstant());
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
