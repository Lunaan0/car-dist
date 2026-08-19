package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.domain.DistAgentSlaRule;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistUserRoleMapper;
import com.ruoyi.backend.mapper.DistAgentSlaRuleMapper;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistBusinessAttributionSnapshotMapper;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 运营预警规则扫描器。
 *
 * <p>该组件只负责从六类业务源识别当前命中的预警并生成候选快照，不负责预警记录的新增、更新和解决。
 * 持久化仍由 {@link DistOpsAlertServiceImpl} 统一编排，确保一次扫描采用同一个检测时间。</p>
 */
@Component
@RequiredArgsConstructor
class OpsWarningScanner {

    static final String WARNING_STAGNANT_ORDER = "stagnant_order";
    static final String WARNING_OVERDUE_REPAYMENT = "overdue_repayment";
    static final String WARNING_INSURANCE_EXPIRED = "insurance_expired";
    static final String WARNING_MAINTENANCE_DUE = "maintenance_due";
    static final String WARNING_BENEFIT_EXPIRED = "benefit_expired";
    static final String WARNING_LEAD_FOLLOW_UP_OVERDUE = "lead_follow_up_overdue";

    private static final String SEVERITY_HIGH = "high";
    private static final String SEVERITY_MEDIUM = "medium";
    private static final int DEFAULT_STAGNANT_ORDER_MINUTES = 48 * 60;
    private static final int LEAD_FOLLOW_UP_DAYS = 3;
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final DistOrderMapper carOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarOrderRepaymentRecordMapper carOrderRepaymentRecordMapper;
    private final DistReferralRecordMapper distReferralRecordMapper;
    private final DistUserRoleMapper distUserRoleMapper;
    private final OpsEntityLookup entityLookup;
    private final DistAgentSlaRuleMapper slaRuleMapper;
    private final CarFinanceCaseMapper financeCaseMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final CarOrderLicenseMapper licenseMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistChargingOrderMapper chargingOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistBusinessAttributionSnapshotMapper attributionMapper;

    /** 按固定顺序执行全部规则，使相同预警编码冲突时的覆盖行为保持稳定。 */
    Map<String, OpsWarningCandidate> scan(LocalDateTime now) {
        Map<String, OpsWarningCandidate> candidates = new LinkedHashMap<>();
        collectStagnantOrders(candidates, now);
        collectOverdueRepayments(candidates, now);
        collectExpiredInsurance(candidates, now);
        collectMaintenanceDue(candidates);
        collectExpiredBenefits(candidates, now);
        collectLeadFollowUpOverdue(candidates, now);
        collectAgentBusinessSla(candidates, now);
        return candidates;
    }

    private void collectStagnantOrders(Map<String, OpsWarningCandidate> candidates, LocalDateTime now) {
        int thresholdMinutes = resolveThresholdMinutes("new_car", "stagnant", DEFAULT_STAGNANT_ORDER_MINUTES);
        Date threshold = DateUtils.toDate(now.minusMinutes(thresholdMinutes));
        List<CarOrder> orders = carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getId, CarOrder::getOrderNo, CarOrder::getUserId, CarOrder::getCustomerUserId,
                CarOrder::getStoreId, CarOrder::getOrderStatus, CarOrder::getCreateTime)
            .in(CarOrder::getOrderStatus, CarOrderStatus.PENDING, CarOrderStatus.PROCESSING)
            .le(CarOrder::getCreateTime, threshold));
        if (orders.isEmpty()) {
            return;
        }
        Map<Long, DistUser> userMap = entityLookup.loadUserMap(orders.stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = entityLookup.loadUserMap(orders.stream().map(entityLookup::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = entityLookup.loadStoreMap(orders.stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrder order : orders) {
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(entityLookup.resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int overdueDays = daysBetween(toLocalDateTime(order.getCreateTime()).toLocalDate(), now.toLocalDate())
                - Math.max(1, thresholdMinutes / 1440);
            String warningCode = buildWarningCode(WARNING_STAGNANT_ORDER, "car_order", order.getId());
            candidates.put(warningCode, new OpsWarningCandidate()
                .setWarningCode(warningCode)
                .setWarningType(WARNING_STAGNANT_ORDER)
                .setWarningName("滞留订单")
                .setSeverity(overdueDays >= 7 ? SEVERITY_HIGH : SEVERITY_MEDIUM)
                .setBusinessType("car_order")
                .setBusinessId(order.getId())
                .setBusinessNo(order.getOrderNo())
                .setRelatedOrderId(order.getId())
                .applySubjectStoreContext(order.getUserId(), user, order.getStoreId(), store)
                .setWarningTitle("订单滞留超过" + thresholdMinutes + "分钟")
                .setWarningContent("订单" + safeValue(order.getOrderNo()) + "当前仍未完结，客户="
                    + resolveDisplayName(customer) + "，负责人=" + resolveDisplayName(user))
                .setMetricValue("滞留" + Math.max(overdueDays, 0) + "天")
                .setOverdueDays(Math.max(overdueDays, 0)));
        }
    }

    private int resolveThresholdMinutes(String businessType, String stageCode, int fallback) {
        DistAgentSlaRule rule = slaRuleMapper.selectOne(new LambdaQueryWrapper<DistAgentSlaRule>()
            .eq(DistAgentSlaRule::getBusinessType, businessType)
            .eq(DistAgentSlaRule::getStageCode, stageCode)
            .eq(DistAgentSlaRule::getEnabled, "1")
            .last("LIMIT 1"));
        return rule == null || rule.getThresholdMinutes() == null || rule.getThresholdMinutes() <= 0
            ? fallback : rule.getThresholdMinutes();
    }

    /** 代理端七类业务统一 SLA；已完成节点不再产生当前预警。 */
    private void collectAgentBusinessSla(Map<String, OpsWarningCandidate> candidates, LocalDateTime now) {
        int financeThreshold = resolveThresholdMinutes("finance", "review", 48 * 60);
        for (CarFinanceCase item : financeCaseMapper.selectList(new LambdaQueryWrapper<CarFinanceCase>()
            .notIn(CarFinanceCase::getStatus, "approved", "funded", "rejected", "cancelled"))) {
            CarOrder order = carOrderMapper.selectById(item.getOrderId());
            addSlaCandidate(candidates, "finance", "金融审核", item.getId(),
                order == null ? null : order.getOrderNo(), order, lastChanged(item), financeThreshold, now);
        }

        int insuranceThreshold = resolveThresholdMinutes("insurance", "issue", 24 * 60);
        for (CarInsurancePolicy item : insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .notIn(CarInsurancePolicy::getStatus, "effective", "expired", "cancelled"))) {
            CarOrder order = carOrderMapper.selectById(item.getOrderId());
            addSlaCandidate(candidates, "insurance", "保险出单", item.getId(),
                item.getPolicyNo(), order, lastChanged(item), insuranceThreshold, now);
        }

        int licenseThreshold = resolveThresholdMinutes("license", "processing", 72 * 60);
        for (CarOrderLicense item : licenseMapper.selectList(new LambdaQueryWrapper<CarOrderLicense>()
            .ne(CarOrderLicense::getLicenseStatus, "completed"))) {
            CarOrder order = carOrderMapper.selectById(item.getOrderId());
            addSlaCandidate(candidates, "license", "牌证办理", item.getId(),
                item.getAcceptanceNo(), order, lastChanged(item), licenseThreshold, now);
        }

        int accessoryThreshold = resolveThresholdMinutes("accessory", "shipment", 48 * 60);
        for (DistAccessoryOrder item : accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>()
            .isNotNull(DistAccessoryOrder::getPaidAt).isNull(DistAccessoryOrder::getShippedAt)
            .isNull(DistAccessoryOrder::getCanceledAt))) {
            addSlaCandidate(candidates, "accessory", "配件发货", item.getId(), item.getOrderNo(),
                item.getStoreId(), item.getUserId(), null, lastChanged(item), accessoryThreshold, now);
        }

        int chargingThreshold = resolveThresholdMinutes("charging", "unfinished", 6 * 60);
        for (DistChargingOrder item : chargingOrderMapper.selectList(new LambdaQueryWrapper<DistChargingOrder>()
            .isNotNull(DistChargingOrder::getStartTime).isNull(DistChargingOrder::getEndTime))) {
            DistBusinessAttributionSnapshot snapshot = attributionMapper.selectOne(
                new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
                    .eq(DistBusinessAttributionSnapshot::getBusinessType, "charging")
                    .eq(DistBusinessAttributionSnapshot::getSourceId, item.getId()).last("LIMIT 1"));
            addSlaCandidate(candidates, "charging", "充电未结束", item.getId(), item.getOrderNo(),
                snapshot == null ? null : snapshot.getStoreId(), item.getUserId(), null,
                item.getStartTime(), chargingThreshold, now);
        }

        int afterSaleThreshold = resolveThresholdMinutes("after_sale", "dispatch", 24 * 60);
        for (DistMaintenanceOrder item : maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .in(DistMaintenanceOrder::getOrderStatus, "0", "1"))) {
            addSlaCandidate(candidates, "maintenance", "维保待派单", item.getId(), item.getOrderNo(),
                item.getStoreId(), item.getUserId(), null, lastChanged(item), afterSaleThreshold, now);
        }
        for (DistRescueOrder item : rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
            .in(DistRescueOrder::getOrderStatus, "0", "1"))) {
            addSlaCandidate(candidates, "rescue", "救援待接单", item.getId(), item.getOrderNo(),
                item.getStoreId(), item.getUserId(), null, lastChanged(item), afterSaleThreshold, now);
        }
    }

    private void addSlaCandidate(Map<String, OpsWarningCandidate> candidates, String businessType,
                                 String stageName, Long businessId, String businessNo, CarOrder order,
                                 LocalDateTime changedAt, int thresholdMinutes, LocalDateTime now) {
        addSlaCandidate(candidates, businessType, stageName, businessId, businessNo,
            order == null ? null : order.getStoreId(), order == null ? null : order.getUserId(),
            order == null ? null : order.getId(), changedAt, thresholdMinutes, now);
    }

    private void addSlaCandidate(Map<String, OpsWarningCandidate> candidates, String businessType,
                                 String stageName, Long businessId, String businessNo, Long storeId,
                                 Long subjectUserId, Long relatedOrderId, LocalDateTime changedAt,
                                 int thresholdMinutes, LocalDateTime now) {
        if (changedAt == null || changedAt.plusMinutes(thresholdMinutes).isAfter(now)) return;
        DistUser user = subjectUserId == null ? null
            : entityLookup.loadUserMap(java.util.Set.of(subjectUserId)).get(subjectUserId);
        DistStore store = storeId == null ? null
            : entityLookup.loadStoreMap(java.util.Set.of(storeId)).get(storeId);
        long overdueMinutes = Math.max(0, ChronoUnit.MINUTES.between(changedAt, now) - thresholdMinutes);
        String warningCode = buildWarningCode("agent_sla_" + businessType, businessType, businessId);
        candidates.put(warningCode, new OpsWarningCandidate()
            .setWarningCode(warningCode).setWarningType("agent_sla_" + businessType)
            .setWarningName(stageName + "SLA").setSeverity(overdueMinutes >= thresholdMinutes ? SEVERITY_HIGH : SEVERITY_MEDIUM)
            .setBusinessType(businessType).setBusinessId(businessId).setBusinessNo(businessNo)
            .setRelatedOrderId(relatedOrderId).applySubjectStoreContext(subjectUserId, user, storeId, store)
            .setWarningTitle(stageName + "超过" + thresholdMinutes + "分钟未推进")
            .setWarningContent("请直属负责人核实当前节点并及时推进")
            .setMetricValue("超时" + overdueMinutes + "分钟")
            .setOverdueDays((int) (overdueMinutes / 1440)));
    }

    private LocalDateTime lastChanged(com.ruoyi.common.core.domain.BaseEntity entity) {
        Date value = entity.getUpdateTime() != null ? entity.getUpdateTime() : entity.getCreateTime();
        return value == null ? null : toLocalDateTime(value);
    }

    private void collectOverdueRepayments(Map<String, OpsWarningCandidate> candidates, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        Set<Long> companyOrderIds = financeCaseMapper.selectList(new LambdaQueryWrapper<CarFinanceCase>()
                .select(CarFinanceCase::getOrderId)
                .eq(CarFinanceCase::getRepaymentRecipientType, "company"))
            .stream().map(CarFinanceCase::getOrderId).collect(Collectors.toSet());
        if (companyOrderIds.isEmpty()) {
            return;
        }
        List<CarOrderRepaymentRecord> repayments = carOrderRepaymentRecordMapper.selectList(
            new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .select(CarOrderRepaymentRecord::getId, CarOrderRepaymentRecord::getOrderId,
                    CarOrderRepaymentRecord::getPeriodNo, CarOrderRepaymentRecord::getDueDate,
                    CarOrderRepaymentRecord::getDueAmountCents, CarOrderRepaymentRecord::getStatus)
                .in(CarOrderRepaymentRecord::getOrderId, companyOrderIds)
                .eq(CarOrderRepaymentRecord::getStatus, "overdue"));
        if (repayments.isEmpty()) {
            return;
        }
        Map<Long, CarOrder> orderMap = entityLookup.loadOrderMap(repayments.stream()
            .map(CarOrderRepaymentRecord::getOrderId).collect(Collectors.toSet()));
        Map<Long, DistUser> userMap = entityLookup.loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = entityLookup.loadUserMap(orderMap.values().stream().map(entityLookup::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = entityLookup.loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderRepaymentRecord repayment : repayments) {
            CarOrder order = orderMap.get(repayment.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(entityLookup.resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int overdueDays = daysBetween(repayment.getDueDate(), today);
            String warningCode = buildWarningCode(WARNING_OVERDUE_REPAYMENT, "repayment", repayment.getId());
            candidates.put(warningCode, new OpsWarningCandidate()
                .setWarningCode(warningCode)
                .setWarningType(WARNING_OVERDUE_REPAYMENT)
                .setWarningName("逾期月供")
                .setSeverity(SEVERITY_HIGH)
                .setBusinessType("repayment")
                .setBusinessId(repayment.getId())
                .setBusinessNo(safeValue(order.getOrderNo()) + "-P" + safeValue(repayment.getPeriodNo()))
                .setRelatedOrderId(order.getId())
                .applySubjectStoreContext(order.getUserId(), user, order.getStoreId(), store)
                .setWarningTitle("月供已逾期")
                .setWarningContent("订单" + safeValue(order.getOrderNo()) + "第" + safeValue(repayment.getPeriodNo())
                    + "期月供未按时支付，客户=" + resolveDisplayName(customer))
                .setMetricValue(centsToYuanText(repayment.getDueAmountCents()))
                .setOverdueDays(overdueDays));
        }
    }

    private void collectExpiredInsurance(Map<String, OpsWarningCandidate> candidates, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        List<CarOrderInfo> orderInfos = carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
            .select(CarOrderInfo::getOrderId, CarOrderInfo::getInsuranceExpireDate)
            .le(CarOrderInfo::getInsuranceExpireDate, today));
        if (orderInfos.isEmpty()) {
            return;
        }
        Map<Long, CarOrder> orderMap = entityLookup.loadOrderMap(orderInfos.stream().map(CarOrderInfo::getOrderId).collect(Collectors.toSet()));
        Map<Long, DistUser> userMap = entityLookup.loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = entityLookup.loadUserMap(orderMap.values().stream().map(entityLookup::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = entityLookup.loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderInfo info : orderInfos) {
            CarOrder order = orderMap.get(info.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(entityLookup.resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int overdueDays = daysBetween(info.getInsuranceExpireDate(), today);
            String warningCode = buildWarningCode(WARNING_INSURANCE_EXPIRED, "car_order_info", info.getOrderId());
            candidates.put(warningCode, new OpsWarningCandidate()
                .setWarningCode(warningCode)
                .setWarningType(WARNING_INSURANCE_EXPIRED)
                .setWarningName("到期未续保")
                .setSeverity(overdueDays >= 15 ? SEVERITY_HIGH : SEVERITY_MEDIUM)
                .setBusinessType("car_order_info")
                .setBusinessId(info.getOrderId())
                .setBusinessNo(order.getOrderNo())
                .setRelatedOrderId(order.getId())
                .applySubjectStoreContext(order.getUserId(), user, order.getStoreId(), store)
                .setWarningTitle("保险已到期未续保")
                .setWarningContent("客户" + resolveDisplayName(customer) + "的车险已到期，订单="
                    + safeValue(order.getOrderNo()) + "，联系电话="
                    + safeValue(customer == null ? null : customer.getPhone()))
                .setMetricValue(info.getInsuranceExpireDate().format(DATE_FORMATTER))
                .setOverdueDays(overdueDays));
        }
    }

    private void collectMaintenanceDue(Map<String, OpsWarningCandidate> candidates) {
        List<CarOrderInfo> orderInfos = carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
            .select(CarOrderInfo::getOrderId, CarOrderInfo::getMaintenanceRemainingKm)
            .isNotNull(CarOrderInfo::getMaintenanceRemainingKm)
            .le(CarOrderInfo::getMaintenanceRemainingKm, 0));
        if (orderInfos.isEmpty()) {
            return;
        }
        Map<Long, CarOrder> orderMap = entityLookup.loadOrderMap(orderInfos.stream().map(CarOrderInfo::getOrderId).collect(Collectors.toSet()));
        Map<Long, DistUser> userMap = entityLookup.loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = entityLookup.loadUserMap(orderMap.values().stream().map(entityLookup::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = entityLookup.loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderInfo info : orderInfos) {
            CarOrder order = orderMap.get(info.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(entityLookup.resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int exceededKm = Math.abs(info.getMaintenanceRemainingKm() == null ? 0 : info.getMaintenanceRemainingKm());
            String warningCode = buildWarningCode(WARNING_MAINTENANCE_DUE, "car_order_info", info.getOrderId());
            candidates.put(warningCode, new OpsWarningCandidate()
                .setWarningCode(warningCode)
                .setWarningType(WARNING_MAINTENANCE_DUE)
                .setWarningName("未保养客户")
                .setSeverity(exceededKm >= 500 ? SEVERITY_HIGH : SEVERITY_MEDIUM)
                .setBusinessType("car_order_info")
                .setBusinessId(info.getOrderId())
                .setBusinessNo(order.getOrderNo())
                .setRelatedOrderId(order.getId())
                .applySubjectStoreContext(order.getUserId(), user, order.getStoreId(), store)
                .setWarningTitle("客户保养已超提醒里程")
                .setWarningContent("客户" + resolveDisplayName(customer) + "尚未完成保养跟进，订单="
                    + safeValue(order.getOrderNo()) + "，联系电话="
                    + safeValue(customer == null ? null : customer.getPhone()))
                .setMetricValue("超出" + exceededKm + "km")
                .setOverdueDays(null));
        }
    }

    private void collectExpiredBenefits(Map<String, OpsWarningCandidate> candidates, LocalDateTime now) {
        List<DistUserRole> userRoles = distUserRoleMapper.selectList(new LambdaQueryWrapper<DistUserRole>()
            .select(DistUserRole::getUserId, DistUserRole::getDistributorExpireAt,
                DistUserRole::getDistributorStatus, DistUserRole::getIsDistributor)
            .eq(DistUserRole::getIsDistributor, Boolean.TRUE)
            .isNotNull(DistUserRole::getDistributorExpireAt)
            .lt(DistUserRole::getDistributorExpireAt, now));
        if (userRoles.isEmpty()) {
            return;
        }
        Map<Long, DistUser> userMap = entityLookup.loadUserMap(userRoles.stream().map(DistUserRole::getUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = entityLookup.loadStoreMap(userMap.values().stream().map(DistUser::getStoreId).collect(Collectors.toSet()));
        for (DistUserRole userRole : userRoles) {
            DistUser user = userMap.get(userRole.getUserId());
            if (user == null) {
                continue;
            }
            DistStore store = storeMap.get(user.getStoreId());
            int overdueDays = daysBetween(userRole.getDistributorExpireAt().toLocalDate(), now.toLocalDate());
            String warningCode = buildWarningCode(WARNING_BENEFIT_EXPIRED, "dist_user_role", userRole.getUserId());
            candidates.put(warningCode, new OpsWarningCandidate()
                .setWarningCode(warningCode)
                .setWarningType(WARNING_BENEFIT_EXPIRED)
                .setWarningName("过期权益")
                .setSeverity(SEVERITY_HIGH)
                .setBusinessType("dist_user_role")
                .setBusinessId(userRole.getUserId())
                .setBusinessNo(user.getUsername())
                .applySubjectStoreContext(user.getId(), user, user.getStoreId(), store)
                .setWarningTitle("分销权益已过期")
                .setWarningContent("合作主体" + resolveDisplayName(user) + "的分销权益已过期，账号="
                    + safeValue(user.getUsername()))
                .setMetricValue(userRole.getDistributorExpireAt().format(DATE_TIME_FORMATTER))
                .setOverdueDays(overdueDays));
        }
    }

    private void collectLeadFollowUpOverdue(Map<String, OpsWarningCandidate> candidates, LocalDateTime now) {
        Date threshold = DateUtils.toDate(now.minusDays(LEAD_FOLLOW_UP_DAYS));
        List<DistReferralRecord> records = distReferralRecordMapper.selectList(new LambdaQueryWrapper<DistReferralRecord>()
            .select(DistReferralRecord::getId, DistReferralRecord::getBusinessNo, DistReferralRecord::getReferrerId,
                DistReferralRecord::getRefereeName, DistReferralRecord::getRefereePhone,
                DistReferralRecord::getOrderId, DistReferralRecord::getStatus, DistReferralRecord::getCreateTime)
            .eq(DistReferralRecord::getStatus, "pending")
            .isNull(DistReferralRecord::getOrderId)
            .le(DistReferralRecord::getCreateTime, threshold));
        if (records.isEmpty()) {
            return;
        }
        Map<Long, DistUser> userMap = entityLookup.loadUserMap(records.stream().map(DistReferralRecord::getReferrerId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = entityLookup.loadStoreMap(userMap.values().stream().map(DistUser::getStoreId).collect(Collectors.toSet()));
        for (DistReferralRecord record : records) {
            DistUser user = userMap.get(record.getReferrerId());
            DistStore store = user == null ? null : storeMap.get(user.getStoreId());
            int overdueDays = daysBetween(toLocalDateTime(record.getCreateTime()).toLocalDate(), now.toLocalDate())
                - LEAD_FOLLOW_UP_DAYS;
            String warningCode = buildWarningCode(WARNING_LEAD_FOLLOW_UP_OVERDUE, "referral_record", record.getId());
            candidates.put(warningCode, new OpsWarningCandidate()
                .setWarningCode(warningCode)
                .setWarningType(WARNING_LEAD_FOLLOW_UP_OVERDUE)
                .setWarningName("超期未跟进线索")
                .setSeverity(overdueDays >= 7 ? SEVERITY_HIGH : SEVERITY_MEDIUM)
                .setBusinessType("referral_record")
                .setBusinessId(record.getId())
                .setBusinessNo(record.getBusinessNo())
                .applySubjectStoreContext(record.getReferrerId(), user,
                    user == null ? null : user.getStoreId(), store)
                .setWarningTitle("线索超期未跟进")
                .setWarningContent("推荐线索" + safeValue(record.getBusinessNo()) + "已超过"
                    + LEAD_FOLLOW_UP_DAYS + "天未转订单，客户=" + safeValue(record.getRefereeName())
                    + "，联系电话=" + safeValue(record.getRefereePhone()))
                .setMetricValue("超期" + Math.max(overdueDays, 0) + "天")
                .setOverdueDays(Math.max(overdueDays, 0)));
        }
    }

    private String buildWarningCode(String warningType, String businessType, Long businessId) {
        return warningType + ":" + businessType + ":" + businessId;
    }

    private String resolveDisplayName(DistUser user) {
        if (user == null) {
            return "-";
        }
        if (StringUtils.isNotEmpty(user.getRealName())) {
            return user.getRealName().trim();
        }
        if (StringUtils.isNotEmpty(user.getUsername())) {
            return user.getUsername().trim();
        }
        return "ID:" + user.getId();
    }

    private String centsToYuanText(Long cents) {
        if (cents == null) {
            return "0.00元";
        }
        return BigDecimal.valueOf(cents).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
            .toPlainString() + "元";
    }

    private int daysBetween(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            return 0;
        }
        return (int) ChronoUnit.DAYS.between(startDate, endDate);
    }

    private LocalDateTime toLocalDateTime(Date date) {
        if (date == null) {
            return LocalDateTime.now();
        }
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    private String safeValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
