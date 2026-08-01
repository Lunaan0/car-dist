package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.mapper.DistUserRoleMapper;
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
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private static final int STAGNANT_ORDER_DAYS = 7;
    private static final int LEAD_FOLLOW_UP_DAYS = 3;
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final DistOrderMapper carOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarOrderRepaymentRecordMapper carOrderRepaymentRecordMapper;
    private final DistReferralRecordMapper distReferralRecordMapper;
    private final DistUserMapper distUserMapper;
    private final DistStoreMapper distStoreMapper;
    private final DistUserRoleMapper distUserRoleMapper;

    /** 按固定顺序执行全部规则，使相同预警编码冲突时的覆盖行为保持稳定。 */
    Map<String, OpsWarningCandidate> scan(LocalDateTime now) {
        Map<String, OpsWarningCandidate> candidates = new LinkedHashMap<>();
        collectStagnantOrders(candidates, now);
        collectOverdueRepayments(candidates, now);
        collectExpiredInsurance(candidates, now);
        collectMaintenanceDue(candidates);
        collectExpiredBenefits(candidates, now);
        collectLeadFollowUpOverdue(candidates, now);
        return candidates;
    }

    private void collectStagnantOrders(Map<String, OpsWarningCandidate> candidates, LocalDateTime now) {
        Date threshold = DateUtils.toDate(now.minusDays(STAGNANT_ORDER_DAYS));
        List<CarOrder> orders = carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getId, CarOrder::getOrderNo, CarOrder::getUserId, CarOrder::getCustomerUserId,
                CarOrder::getStoreId, CarOrder::getOrderStatus, CarOrder::getCreateTime)
            .in(CarOrder::getOrderStatus, CarOrderStatus.PENDING, CarOrderStatus.PROCESSING)
            .le(CarOrder::getCreateTime, threshold));
        if (orders.isEmpty()) {
            return;
        }
        Map<Long, DistUser> userMap = loadUserMap(orders.stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orders.stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(orders.stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrder order : orders) {
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int overdueDays = daysBetween(toLocalDateTime(order.getCreateTime()).toLocalDate(), now.toLocalDate())
                - STAGNANT_ORDER_DAYS;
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
                .setWarningTitle("订单滞留超过" + STAGNANT_ORDER_DAYS + "天")
                .setWarningContent("订单" + safeValue(order.getOrderNo()) + "当前仍未完结，客户="
                    + resolveDisplayName(customer) + "，负责人=" + resolveDisplayName(user))
                .setMetricValue("滞留" + Math.max(overdueDays, 0) + "天")
                .setOverdueDays(Math.max(overdueDays, 0)));
        }
    }

    private void collectOverdueRepayments(Map<String, OpsWarningCandidate> candidates, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        List<CarOrderRepaymentRecord> repayments = carOrderRepaymentRecordMapper.selectList(
            new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .select(CarOrderRepaymentRecord::getId, CarOrderRepaymentRecord::getOrderId,
                    CarOrderRepaymentRecord::getPeriodNo, CarOrderRepaymentRecord::getDueDate,
                    CarOrderRepaymentRecord::getDueAmountCents, CarOrderRepaymentRecord::getStatus)
                .lt(CarOrderRepaymentRecord::getDueDate, today)
                .ne(CarOrderRepaymentRecord::getStatus, "paid"));
        if (repayments.isEmpty()) {
            return;
        }
        Map<Long, CarOrder> orderMap = loadOrderMap(repayments.stream()
            .map(CarOrderRepaymentRecord::getOrderId).collect(Collectors.toSet()));
        Map<Long, DistUser> userMap = loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orderMap.values().stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderRepaymentRecord repayment : repayments) {
            CarOrder order = orderMap.get(repayment.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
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
        Map<Long, CarOrder> orderMap = loadOrderMap(orderInfos.stream().map(CarOrderInfo::getOrderId).collect(Collectors.toSet()));
        Map<Long, DistUser> userMap = loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orderMap.values().stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderInfo info : orderInfos) {
            CarOrder order = orderMap.get(info.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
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
        Map<Long, CarOrder> orderMap = loadOrderMap(orderInfos.stream().map(CarOrderInfo::getOrderId).collect(Collectors.toSet()));
        Map<Long, DistUser> userMap = loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orderMap.values().stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderInfo info : orderInfos) {
            CarOrder order = orderMap.get(info.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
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
        Map<Long, DistUser> userMap = loadUserMap(userRoles.stream().map(DistUserRole::getUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(userMap.values().stream().map(DistUser::getStoreId).collect(Collectors.toSet()));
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
        Map<Long, DistUser> userMap = loadUserMap(records.stream().map(DistReferralRecord::getReferrerId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(userMap.values().stream().map(DistUser::getStoreId).collect(Collectors.toSet()));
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

    private Map<Long, CarOrder> loadOrderMap(Collection<Long> orderIds) {
        Set<Long> validIds = normalizeIds(orderIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return carOrderMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(CarOrder::getId, item -> item));
    }

    private Map<Long, DistUser> loadUserMap(Collection<Long> userIds) {
        Set<Long> validIds = normalizeIds(userIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distUserMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(DistUser::getId, item -> item));
    }

    private Map<Long, DistStore> loadStoreMap(Collection<Long> storeIds) {
        Set<Long> validIds = normalizeIds(storeIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distStoreMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(DistStore::getId, item -> item));
    }

    private Set<Long> normalizeIds(Collection<Long> ids) {
        if (ids == null) {
            return Collections.emptySet();
        }
        return ids.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** 历史订单未写入 customerUserId 时回退到 userId，避免老数据丢失客户上下文。 */
    private Long resolveCustomerUserId(CarOrder order) {
        if (order == null) {
            return null;
        }
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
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
