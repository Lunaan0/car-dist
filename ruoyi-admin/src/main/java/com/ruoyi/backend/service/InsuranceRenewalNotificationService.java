package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 门店续保自动提醒的扫描与发送编排。
 *
 * <p>扫描和派发刻意拆成两个阶段：扫描只向 Outbox 写入稳定幂等事件，消费者在发送前重新读取保单、
 * 订单、店长和提醒设置。这样即使保单已续保、店长调店或关闭提醒，也不会因队列中的旧事件误发。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InsuranceRenewalNotificationService {

    public static final String EVENT_TYPE_INSURANCE_RENEWAL_DUE = "INSURANCE_RENEWAL_DUE";

    private static final String POLICY_STATUS_EFFECTIVE = "effective";
    private static final int DEFAULT_DAYS_BEFORE = 7;
    private static final int MAX_DAYS_BEFORE = 365;

    private final CarInsurancePolicyMapper carInsurancePolicyMapper;
    private final ICarOrderService carOrderService;
    private final IDistUserService distUserService;
    private final IDistUserReminderSettingService reminderSettingService;
    private final BusinessOutboxService outboxService;
    private final SalesmanBusinessNotificationService notificationService;
    private final ObjectMapper objectMapper;

    /**
     * 扫描进入有效店长提醒窗口的保单，并按店长维度写入待发送事件。
     *
     * <p>未配置提醒设置时采用既有工作台的 7 天默认窗口；显式关闭保险提醒的店长不生成事件。
     * 已交付订单是门店续保的前置条件，未交付车辆不应进入续保触达。</p>
     */
    public void enqueueDueNotifications() {
        LocalDate today = LocalDate.now();
        List<CarInsurancePolicy> policies = carInsurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getStatus, POLICY_STATUS_EFFECTIVE)
            .isNotNull(CarInsurancePolicy::getExpiryDate)
            .between(CarInsurancePolicy::getExpiryDate, today, today.plusDays(MAX_DAYS_BEFORE)));
        if (policies == null || policies.isEmpty()) {
            return;
        }

        Map<Long, CarOrder> deliveredOrderMap = loadDeliveredOrders(policies);
        if (deliveredOrderMap.isEmpty()) {
            return;
        }
        Map<Long, List<DistUser>> managersByStore = loadActiveManagersByStore(deliveredOrderMap.values());
        if (managersByStore.isEmpty()) {
            return;
        }
        Map<Long, DistUserReminderSetting> settingsByUser = loadSettingsByUser(managersByStore.values());

        for (CarInsurancePolicy policy : policies) {
            CarOrder order = deliveredOrderMap.get(policy.getOrderId());
            if (order == null || order.getStoreId() == null) {
                continue;
            }
            long daysUntilExpiry = ChronoUnit.DAYS.between(today, policy.getExpiryDate());
            for (DistUser manager : managersByStore.getOrDefault(order.getStoreId(), Collections.emptyList())) {
                DistUserReminderSetting setting = settingsByUser.get(manager.getId());
                if (!isInsuranceReminderEnabled(setting)) {
                    continue;
                }
                int daysBefore = resolveDaysBefore(setting);
                if (daysUntilExpiry <= daysBefore) {
                    appendDueEvent(policy, manager, daysBefore);
                }
            }
        }
    }

    /** 消费 Outbox 事件前再次校验实时状态，失效事件直接视为已处理。 */
    public void dispatchDueNotification(BusinessOutbox event) {
        if (event == null || !EVENT_TYPE_INSURANCE_RENEWAL_DUE.equals(event.getEventType())) {
            return;
        }
        RenewalEventPayload payload = readPayload(event);
        if (payload == null) {
            return;
        }
        CarInsurancePolicy policy = carInsurancePolicyMapper.selectById(payload.policyId());
        DistUser manager = distUserService.getById(payload.managerUserId());
        if (policy == null || manager == null || !POLICY_STATUS_EFFECTIVE.equals(policy.getStatus())
            || policy.getExpiryDate() == null || !policy.getExpiryDate().equals(payload.expiryDate())
            || !isActiveStoreManager(manager)) {
            return;
        }
        CarOrder order = carOrderService.getById(policy.getOrderId());
        if (order == null || order.getDeliveredTime() == null || order.getStoreId() == null
            || !order.getStoreId().equals(manager.getStoreId())) {
            return;
        }
        DistUserReminderSetting setting = reminderSettingService.getOne(new LambdaQueryWrapper<DistUserReminderSetting>()
            .eq(DistUserReminderSetting::getUserId, manager.getId()).last("LIMIT 1"));
        if (!isInsuranceReminderEnabled(setting) || resolveDaysBefore(setting) != payload.daysBefore()) {
            return;
        }
        long daysUntilExpiry = ChronoUnit.DAYS.between(LocalDate.now(), policy.getExpiryDate());
        if (daysUntilExpiry < 0 || daysUntilExpiry > payload.daysBefore()) {
            return;
        }
        notificationService.notifyInsuranceRenewalDue(order, policy, manager, (int) daysUntilExpiry, payload.daysBefore());
    }

    private Map<Long, CarOrder> loadDeliveredOrders(List<CarInsurancePolicy> policies) {
        Set<Long> orderIds = policies.stream()
            .map(CarInsurancePolicy::getOrderId)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet());
        if (orderIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CarOrder> orders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .in(CarOrder::getId, orderIds)
            .isNotNull(CarOrder::getDeliveredTime));
        if (orders == null || orders.isEmpty()) {
            return Collections.emptyMap();
        }
        return orders.stream().filter(order -> order.getId() != null)
            .collect(Collectors.toMap(CarOrder::getId, order -> order, (left, right) -> left, LinkedHashMap::new));
    }

    private Map<Long, List<DistUser>> loadActiveManagersByStore(Collection<CarOrder> orders) {
        Set<Long> storeIds = orders.stream().map(CarOrder::getStoreId).filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet());
        if (storeIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DistUser> managers = distUserService.list(new LambdaQueryWrapper<DistUser>()
            .in(DistUser::getStoreId, storeIds)
            .eq(DistUser::getRoleType, DistUserRoleType.STORE)
            .eq(DistUser::getStatus, false)
            .and(wrapper -> wrapper.isNull(DistUser::getJobStatus)
                .or().eq(DistUser::getJobStatus, "")
                .or().eq(DistUser::getJobStatus, "active")));
        if (managers == null || managers.isEmpty()) {
            return Collections.emptyMap();
        }
        return managers.stream().filter(manager -> manager.getId() != null && manager.getStoreId() != null)
            .collect(Collectors.groupingBy(DistUser::getStoreId, LinkedHashMap::new, Collectors.toList()));
    }

    private Map<Long, DistUserReminderSetting> loadSettingsByUser(Collection<List<DistUser>> managerGroups) {
        Set<Long> userIds = managerGroups.stream().flatMap(Collection::stream).map(DistUser::getId)
            .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DistUserReminderSetting> settings = reminderSettingService.list(new LambdaQueryWrapper<DistUserReminderSetting>()
            .in(DistUserReminderSetting::getUserId, userIds));
        if (settings == null || settings.isEmpty()) {
            return Collections.emptyMap();
        }
        return settings.stream().filter(setting -> setting.getUserId() != null)
            .collect(Collectors.toMap(DistUserReminderSetting::getUserId, setting -> setting, (left, right) -> left));
    }

    private void appendDueEvent(CarInsurancePolicy policy, DistUser manager, int daysBefore) {
        String idempotencyKey = "insurance-renewal-due:" + policy.getId() + ":" + manager.getId() + ":"
            + policy.getExpiryDate() + ":" + daysBefore;
        outboxService.append("insurance_policy", policy.getId(), EVENT_TYPE_INSURANCE_RENEWAL_DUE, idempotencyKey,
            Map.of("policyId", policy.getId(), "managerUserId", manager.getId(),
                "expiryDate", policy.getExpiryDate().toString(), "daysBefore", daysBefore));
    }

    private RenewalEventPayload readPayload(BusinessOutbox event) {
        try {
            JsonNode payload = objectMapper.readTree(event.getPayloadJson());
            long policyId = payload.path("policyId").asLong(0L);
            long managerUserId = payload.path("managerUserId").asLong(0L);
            String expiryDate = payload.path("expiryDate").asText();
            int daysBefore = payload.path("daysBefore").asInt(0);
            if (policyId <= 0 || managerUserId <= 0 || StringUtils.isBlank(expiryDate) || daysBefore <= 0) {
                log.warn("续保提醒事件参数不完整，eventId={}", event.getEventId());
                return null;
            }
            return new RenewalEventPayload(policyId, managerUserId, LocalDate.parse(expiryDate), daysBefore);
        } catch (Exception ex) {
            log.warn("续保提醒事件解析失败，eventId={}", event.getEventId(), ex);
            return null;
        }
    }

    private boolean isInsuranceReminderEnabled(DistUserReminderSetting setting) {
        return setting == null || !Integer.valueOf(0).equals(setting.getInsuranceEnabled());
    }

    private int resolveDaysBefore(DistUserReminderSetting setting) {
        Integer configured = setting == null ? null : setting.getInsuranceDaysBefore();
        if (configured == null || configured <= 0) {
            return DEFAULT_DAYS_BEFORE;
        }
        return Math.min(configured, MAX_DAYS_BEFORE);
    }

    private boolean isActiveStoreManager(DistUser manager) {
        return manager.getRoleType() == DistUserRoleType.STORE && manager.getStoreId() != null
            && !Boolean.TRUE.equals(manager.getStatus())
            && (StringUtils.isBlank(manager.getJobStatus()) || "active".equals(manager.getJobStatus()));
    }

    private record RenewalEventPayload(long policyId, long managerUserId, LocalDate expiryDate, int daysBefore) { }
}
