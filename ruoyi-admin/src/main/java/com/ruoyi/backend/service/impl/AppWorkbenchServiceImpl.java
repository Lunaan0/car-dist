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
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AppWorkbenchServiceImpl implements AppWorkbenchService {

    private static final String REFERRAL_STATUS_PENDING = "pending";
    private static final String REFERRAL_STATUS_ORDERED = "ordered";
    private static final String REFERRAL_STATUS_DELIVERED = "delivered";
    private static final String REFERRAL_STATUS_COMPLETED = "completed";
    private static final String REFERRAL_STATUS_CANCELLED = "cancelled";

    private static final String MAINTENANCE_STATUS_COMPLETED = "3";
    private static final String MAINTENANCE_STATUS_CANCELLED = "4";
    private static final String RESCUE_STATUS_COMPLETED = "3";
    private static final String RESCUE_STATUS_CANCELLED = "4";

    private static final int ACCESSORY_STATUS_COMPLETED = 2;
    private static final int ACCESSORY_STATUS_CANCELLED = 3;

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

    @Override
    public AppWorkbenchVO getWorkbench(Long distUserId) {
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            return null;
        }

        LocalDateTime now = LocalDateTime.now();
        Date dayStart = toDate(now.toLocalDate().atStartOfDay());
        Date nextDayStart = toDate(now.toLocalDate().plusDays(1).atStartOfDay());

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
        return Math.toIntExact(distAccessoryOrderService.count(new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getUserId, distUserId)
            .notIn(DistAccessoryOrder::getOrderStatus, ACCESSORY_STATUS_COMPLETED, ACCESSORY_STATUS_CANCELLED)));
    }

    private int countPendingMaintenanceOrders(Long distUserId) {
        return Math.toIntExact(distMaintenanceOrderService.count(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .notIn(DistMaintenanceOrder::getOrderStatus, MAINTENANCE_STATUS_COMPLETED, MAINTENANCE_STATUS_CANCELLED)));
    }

    private int countPendingRescueOrders(Long distUserId) {
        return Math.toIntExact(distRescueOrderService.count(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getUserId, distUserId)
            .notIn(DistRescueOrder::getOrderStatus, RESCUE_STATUS_COMPLETED, RESCUE_STATUS_CANCELLED)));
    }

    private Long calculateTodayPerformanceCents(Long distUserId, Date dayStart, Date nextDayStart) {
        long totalCents = 0L;

        List<CarOrder> todayCarOrders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getReferrerUserId, distUserId)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .ge(CarOrder::getCreateTime, dayStart)
            .lt(CarOrder::getCreateTime, nextDayStart));
        for (CarOrder order : safeList(todayCarOrders)) {
            totalCents += order.getTotalAmount() != null ? order.getTotalAmount() : 0L;
        }

        List<DistAccessoryOrder> todayAccessoryOrders = distAccessoryOrderService.list(new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getUserId, distUserId)
            .ne(DistAccessoryOrder::getOrderStatus, ACCESSORY_STATUS_CANCELLED)
            .ge(DistAccessoryOrder::getCreateTime, dayStart)
            .lt(DistAccessoryOrder::getCreateTime, nextDayStart));
        for (DistAccessoryOrder order : safeList(todayAccessoryOrders)) {
            totalCents += yuanToCents(order.getPayAmount());
        }

        List<DistMaintenanceOrder> todayMaintenanceOrders = distMaintenanceOrderService.list(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .ne(DistMaintenanceOrder::getOrderStatus, MAINTENANCE_STATUS_CANCELLED)
            .ge(DistMaintenanceOrder::getCreateTime, dayStart)
            .lt(DistMaintenanceOrder::getCreateTime, nextDayStart));
        for (DistMaintenanceOrder order : safeList(todayMaintenanceOrders)) {
            totalCents += yuanToCents(order.getTotalAmount());
        }

        List<DistRescueOrder> todayRescueOrders = distRescueOrderService.list(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getUserId, distUserId)
            .ne(DistRescueOrder::getOrderStatus, RESCUE_STATUS_CANCELLED)
            .ge(DistRescueOrder::getCreateTime, dayStart)
            .lt(DistRescueOrder::getCreateTime, nextDayStart));
        for (DistRescueOrder order : safeList(todayRescueOrders)) {
            totalCents += yuanToCents(order.getTotalAmount());
        }
        return totalCents;
    }

    private ReminderContext buildReminderContext(Long distUserId) {
        DistUserReminderSetting setting = distUserReminderSettingService.getOne(new LambdaQueryWrapper<DistUserReminderSetting>()
            .eq(DistUserReminderSetting::getUserId, distUserId)
            .last("limit 1"));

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
        for (CarOrderInfo orderInfo : safeList(orderInfos)) {
            if (isMonthlyPaymentDueSoon(orderInfo, today, monthlyDaysBefore)) {
                monthlyPaymentCount++;
            }
            if (isMaintenanceDueSoon(orderInfo, maintenanceKmBefore)) {
                maintenanceCount++;
            }
            if (isInsuranceDueSoon(orderInfo, insuranceDaysBefore)) {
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

    private boolean isInsuranceDueSoon(CarOrderInfo orderInfo, int daysBefore) {
        Integer expireDays = orderInfo.getInsuranceExpireDays();
        return expireDays != null && expireDays <= daysBefore;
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

    private List<AppWorkbenchVO.ActivityVO> buildLatestActivities(Long distUserId) {
        List<AppWorkbenchVO.ActivityVO> activities = new ArrayList<>();
        activities.addAll(buildReferralActivities(distUserId));
        activities.addAll(buildCarOrderActivities(distUserId));
        activities.addAll(buildAccessoryActivities(distUserId));
        activities.addAll(buildMaintenanceActivities(distUserId));
        activities.addAll(buildRescueActivities(distUserId));

        activities.sort(Comparator.comparing(AppWorkbenchVO.ActivityVO::getActionTime,
            Comparator.nullsLast(Comparator.reverseOrder())));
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
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }

        List<AppWorkbenchVO.ActivityVO> activities = new ArrayList<>();
        for (DistReferralRecord record : records) {
            LocalDateTime actionTime = firstNonNull(record.getPaidAt(), record.getDeliveryTime(), record.getOrderPaidTime(),
                record.getBindTime(), toLocalDateTime(record.getCreateTime()));
            activities.add(AppWorkbenchVO.ActivityVO.builder()
                .type("lead")
                .title(resolveReferralTitle(record.getStatus()))
                .subtitle(buildReferralSubtitle(record))
                .status(record.getStatus())
                .statusText(resolveReferralStatusText(record.getStatus()))
                .businessId(record.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build());
        }
        return activities;
    }

    private List<AppWorkbenchVO.ActivityVO> buildCarOrderActivities(Long distUserId) {
        List<CarOrder> orders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getReferrerUserId, distUserId)
            .orderByDesc(CarOrder::getId)
            .last("limit 5"));
        if (orders == null || orders.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> orderIds = orders.stream().map(CarOrder::getId).filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, CarOrderInfo> orderInfoMap = new HashMap<>();
        if (!orderIds.isEmpty()) {
            List<CarOrderInfo> infos = carOrderInfoService.list(new LambdaQueryWrapper<CarOrderInfo>()
                .in(CarOrderInfo::getOrderId, orderIds));
            for (CarOrderInfo info : safeList(infos)) {
                orderInfoMap.put(info.getOrderId(), info);
            }
        }

        List<AppWorkbenchVO.ActivityVO> activities = new ArrayList<>();
        for (CarOrder order : orders) {
            CarOrderInfo orderInfo = orderInfoMap.get(order.getId());
            LocalDateTime actionTime = firstNonNull(order.getOrderPaidTime(), toLocalDateTime(order.getCreateTime()));
            activities.add(AppWorkbenchVO.ActivityVO.builder()
                .type("car_order")
                .title(resolveCarOrderTitle(order.getOrderStatus()))
                .subtitle(buildCarOrderSubtitle(order, orderInfo))
                .status(order.getOrderStatus() != null ? order.getOrderStatus().getCode() : "")
                .statusText(order.getOrderStatus() != null ? order.getOrderStatus().getMessage() : "")
                .businessId(order.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build());
        }
        return activities;
    }

    private List<AppWorkbenchVO.ActivityVO> buildAccessoryActivities(Long distUserId) {
        List<DistAccessoryOrder> orders = distAccessoryOrderService.list(new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getUserId, distUserId)
            .orderByDesc(DistAccessoryOrder::getId)
            .last("limit 5"));
        if (orders == null || orders.isEmpty()) {
            return Collections.emptyList();
        }

        List<AppWorkbenchVO.ActivityVO> activities = new ArrayList<>();
        for (DistAccessoryOrder order : orders) {
            LocalDateTime actionTime = toLocalDateTime(order.getCreateTime());
            activities.add(AppWorkbenchVO.ActivityVO.builder()
                .type("accessory_order")
                .title("配件订单" + resolveAccessoryStatusText(order.getOrderStatus()))
                .subtitle(defaultText(order.getReceiverName(), order.getOrderNo()))
                .status(order.getOrderStatus() != null ? String.valueOf(order.getOrderStatus()) : "")
                .statusText(resolveAccessoryStatusText(order.getOrderStatus()))
                .businessId(order.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build());
        }
        return activities;
    }

    private List<AppWorkbenchVO.ActivityVO> buildMaintenanceActivities(Long distUserId) {
        List<DistMaintenanceOrder> orders = distMaintenanceOrderService.list(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .orderByDesc(DistMaintenanceOrder::getId)
            .last("limit 5"));
        if (orders == null || orders.isEmpty()) {
            return Collections.emptyList();
        }

        List<AppWorkbenchVO.ActivityVO> activities = new ArrayList<>();
        for (DistMaintenanceOrder order : orders) {
            LocalDateTime actionTime = toLocalDateTime(order.getCreateTime());
            activities.add(AppWorkbenchVO.ActivityVO.builder()
                .type("maintenance_order")
                .title("售后工单" + resolveMaintenanceStatusText(order.getOrderStatus()))
                .subtitle(buildMaintenanceSubtitle(order))
                .status(order.getOrderStatus())
                .statusText(resolveMaintenanceStatusText(order.getOrderStatus()))
                .businessId(order.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build());
        }
        return activities;
    }

    private List<AppWorkbenchVO.ActivityVO> buildRescueActivities(Long distUserId) {
        List<DistRescueOrder> orders = distRescueOrderService.list(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getUserId, distUserId)
            .orderByDesc(DistRescueOrder::getId)
            .last("limit 5"));
        if (orders == null || orders.isEmpty()) {
            return Collections.emptyList();
        }

        List<AppWorkbenchVO.ActivityVO> activities = new ArrayList<>();
        for (DistRescueOrder order : orders) {
            LocalDateTime actionTime = firstNonNull(order.getFinishTime(), toLocalDateTime(order.getCreateTime()));
            activities.add(AppWorkbenchVO.ActivityVO.builder()
                .type("rescue_order")
                .title("救援工单" + resolveRescueStatusText(order.getOrderStatus()))
                .subtitle(buildRescueSubtitle(order))
                .status(order.getOrderStatus())
                .statusText(resolveRescueStatusText(order.getOrderStatus()))
                .businessId(order.getId())
                .actionTime(actionTime)
                .actionTimeText(formatActivityTime(actionTime))
                .build());
        }
        return activities;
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
        if (orderInfo != null && defaultString(orderInfo.getCustomerName()).length() > 0) {
            return orderInfo.getCustomerName() + " 的订单";
        }
        return defaultText(order.getOrderNo(), "购车订单");
    }

    private String resolveAccessoryStatusText(Integer status) {
        if (status == null) {
            return "状态更新";
        }
        if (status == 0) {
            return "待支付";
        }
        if (status == 1) {
            return "处理中";
        }
        if (status == ACCESSORY_STATUS_COMPLETED) {
            return "已完成";
        }
        if (status == ACCESSORY_STATUS_CANCELLED) {
            return "已取消";
        }
        return "状态更新";
    }

    private String resolveMaintenanceStatusText(String status) {
        if ("0".equals(status)) {
            return "待接单";
        }
        if ("1".equals(status)) {
            return "已接单";
        }
        if ("2".equals(status)) {
            return "服务中";
        }
        if (MAINTENANCE_STATUS_COMPLETED.equals(status)) {
            return "已完成";
        }
        if (MAINTENANCE_STATUS_CANCELLED.equals(status)) {
            return "已取消";
        }
        return "状态更新";
    }

    private String buildMaintenanceSubtitle(DistMaintenanceOrder order) {
        String dateText = order.getAppointmentDate() != null ? order.getAppointmentDate().toString() : "";
        if (!defaultString(order.getContactName()).isEmpty() && !dateText.isEmpty()) {
            return order.getContactName() + " " + dateText;
        }
        return defaultText(order.getOrderNo(), "保养订单");
    }

    private String resolveRescueStatusText(String status) {
        if ("0".equals(status)) {
            return "已确认";
        }
        if ("1".equals(status)) {
            return "赶来中";
        }
        if ("2".equals(status)) {
            return "救援中";
        }
        if (RESCUE_STATUS_COMPLETED.equals(status)) {
            return "已完成";
        }
        if (RESCUE_STATUS_CANCELLED.equals(status)) {
            return "已取消";
        }
        return "状态更新";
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
