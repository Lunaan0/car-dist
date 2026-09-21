package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.impl.DistBusinessAttributionSnapshotServiceImpl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistAccessoryOrder;
import com.ruoyi.server.entity.domain.DistChargingOrder;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.CommissionBusinessRuleDTO;
import com.ruoyi.server.entity.dto.CommissionLevelRateDTO;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.enums.AccessoryOrderStatus;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.service.IDistAccessoryOrderService;
import com.ruoyi.server.service.IDistReferralIncomeDetailService;
import com.ruoyi.server.service.ICarOrderService;
import com.ruoyi.server.service.IDeliveryRuleConfigService;
import com.ruoyi.server.service.IDistChargingOrderService;
import com.ruoyi.server.service.IDistMaintenanceOrderService;
import com.ruoyi.server.service.IDistRescueOrderService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.FinanceComplianceService;
import com.ruoyi.server.service.IDistBusinessAttributionSnapshotService;
import com.ruoyi.server.utils.DistUserDisplayUtils;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 财务台账来源同步与多业务分佣计算组件。
 *
 * <p>该组件只处理可追溯业务来源到财务台账的映射、失效来源冲正和佣金规则快照，
 * 不负责结算单、提现单及其审核状态机。事务由调用方统一控制。</p>
 */
@RequiredArgsConstructor
@Deprecated(forRemoval = false)
class FinanceCommissionSyncService {

    private static final String TYPE_COMMISSION = "commission";
    private static final String TYPE_DELIVERY = "delivery_service_fee";
    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_SETTLED = "settled";

    private final DistFinanceLedgerMapper ledgerMapper;
    private final IDistReferralIncomeDetailService referralIncomeService;
    private final ICarOrderService carOrderService;
    private final IDistUserService distUserService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistAccessoryOrderService accessoryOrderService;
    private final IDistChargingOrderService chargingOrderService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final FinanceComplianceService financeComplianceService;

    void syncSourceLedgers() {
        reverseInvalidOpenLedgers();
        List<DistReferralIncomeDetail> incomes = referralIncomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .in(DistReferralIncomeDetail::getIncomeStatus,
                    STATUS_PENDING, STATUS_AVAILABLE, STATUS_SETTLED));
        Map<Long, DistUser> userMap = loadUsers(incomes.stream()
            .map(DistReferralIncomeDetail::getUserId).toList());
        for (DistReferralIncomeDetail income : incomes) {
            if (income.getUserId() == null || income.getAmountCents() == null || income.getAmountCents() == 0) {
                continue;
            }
            DistUser user = userMap.get(income.getUserId());
            upsertSourceLedger(TYPE_COMMISSION, income.getBusinessType(), "referral_income",
                income.getId(), income.getBusinessNo(), income.getUserId(),
            user == null ? null : DistUserDisplayUtils.displayName(user), income.getStoreId(), income.getAmountCents(),
                normalizeIncomeStatus(income.getIncomeStatus()),
                DateUtils.toLocalDateTime(income.getCreateTime()), income.getAvailableTime());
        }

        // 已交付订单同时参与服务费同步和层级佣金核算，避免对订单表重复执行全量查询。
        List<CarOrder> orders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .isNotNull(CarOrder::getDeliveredTime));
        Map<Long, DistUser> orderUserMap = loadUsers(orders.stream().map(CarOrder::getUserId).toList());
        for (CarOrder order : orders) {
            if (order.getUserId() == null || order.getDeliveredTime() == null
                || order.getServiceFee() == null || order.getServiceFee() <= 0) {
                continue;
            }
            DistUser user = orderUserMap.get(order.getUserId());
            upsertSourceLedger(TYPE_DELIVERY, "new_car", "car_order_service_fee",
                order.getId(), order.getOrderNo(), order.getUserId(),
            user == null ? null : DistUserDisplayUtils.displayName(user), order.getStoreId(), order.getServiceFee(),
                "settled".equals(String.valueOf(order.getServiceFeeStatus()).toLowerCase())
                    ? STATUS_SETTLED : STATUS_AVAILABLE,
                order.getDeliveredTime(), order.getDeliveredTime());
        }

        // 同一轮同步共享完整用户索引，避免每笔订单沿父链形成 N+1 查询。
        Map<Long, DistUser> commissionUserIndex = distUserService.list().stream()
            .collect(Collectors.toMap(DistUser::getId, Function.identity()));
        syncDeliveredOrderCommissions(orders, commissionUserIndex);
        syncOtherBusinessCommissions(commissionUserIndex);
    }

    /**
     * 检查台账来源当前是否仍满足入账条件；付款前校验与自动冲正必须使用同一套口径。
     */
    boolean isSourceEligible(DistFinanceLedger ledger) {
        if (ledger == null || ledger.getSourceId() == null || StringUtils.isEmpty(ledger.getSourceType())) {
            return false;
        }
        return switch (ledger.getSourceType()) {
            case "referral_income" -> {
                DistReferralIncomeDetail income = referralIncomeService.getById(ledger.getSourceId());
                yield income != null && (STATUS_PENDING.equals(income.getIncomeStatus())
                    || STATUS_AVAILABLE.equals(income.getIncomeStatus())
                    || STATUS_SETTLED.equals(income.getIncomeStatus()));
            }
            case "car_order_service_fee" -> {
                CarOrder order = carOrderService.getById(ledger.getSourceId());
                yield order != null && !Boolean.FALSE.equals(order.getCommissionEligible())
                    && order.getServiceFee() != null && order.getServiceFee() > 0
                    && order.getDeliveredTime() != null;
            }
            case "car_order_commission" -> {
                CarOrder order = carOrderService.getById(ledger.getSourceId());
                yield order != null && !Boolean.FALSE.equals(order.getCommissionEligible())
                    && "new_car".equals(order.getOrderType())
                    && order.getDeliveredTime() != null && order.getTotalAmount() != null
                    && order.getTotalAmount() > 0;
            }
            case "accessory_order_commission" -> {
                DistAccessoryOrder order = accessoryOrderService.getById(ledger.getSourceId());
                yield order != null && order.getPaidAt() != null && order.getOrderStatus() != null
                    && !AccessoryOrderStatus.WAIT_PAY.getCode().equals(order.getOrderStatus())
                    && !AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())
                    && order.getPayAmount() != null && order.getPayAmount().compareTo(BigDecimal.ZERO) > 0;
            }
            case "charging_order_commission" -> {
                DistChargingOrder order = chargingOrderService.getById(ledger.getSourceId());
                yield order != null && order.getOrderStatus() != null && order.getPayStatus() != null
                    && order.getOrderStatus().getCode() == 2 && order.getPayStatus().getCode() == 1;
            }
            case "maintenance_order_commission" -> {
                DistMaintenanceOrder order = maintenanceOrderService.getById(ledger.getSourceId());
                yield order != null && "3".equals(order.getOrderStatus())
                    && "1".equals(order.getPayStatus());
            }
            case "rescue_order_commission" -> {
                DistRescueOrder order = rescueOrderService.getById(ledger.getSourceId());
                yield order != null && "3".equals(order.getOrderStatus())
                    && "1".equals(order.getPayStatus());
            }
            case "insurance_policy_commission" -> {
                CarInsurancePolicy policy = insurancePolicyMapper.selectById(ledger.getSourceId());
                yield policy != null && "effective".equals(policy.getStatus())
                    && "1".equals(policy.getPayStatus()) && policy.getPremiumCents() != null
                    && policy.getPremiumCents() > 0;
            }
            // 历史环境可能存在尚未迁移到当前版本的来源类型，保留它们供人工审计，不能自动冲正。
            default -> true;
        };
    }

    private void reverseInvalidOpenLedgers() {
        List<DistFinanceLedger> openLedgers = ledgerMapper.selectList(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE));
        for (DistFinanceLedger ledger : openLedgers) {
            if (!isSourceEligible(ledger)) {
                updateLedgerStatus(ledger.getId(), "reversed");
            }
        }
    }

    /** 其余业务沿用同一分销链和规则快照，完成条件由各自订单状态决定。 */
    private void syncOtherBusinessCommissions(Map<Long, DistUser> commissionUserIndex) {
        Map<String, CommissionBusinessRuleDTO> rules = deliveryRuleConfigService.getConfig()
            .getBusinessRules().stream()
            .filter(item -> Boolean.TRUE.equals(item.getEnabled()))
            .collect(Collectors.toMap(CommissionBusinessRuleDTO::getBusinessType,
                Function.identity(), (left, right) -> left));
        syncAccessoryCommissions(rules.get("accessory"), commissionUserIndex);
        syncChargingCommissions(rules.get("charging"), commissionUserIndex);
        syncAfterSaleCommissions(rules.get("after_sale"), commissionUserIndex);
        syncInsuranceCommissions(rules.get("insurance"), commissionUserIndex);
    }

    private void syncAccessoryCommissions(CommissionBusinessRuleDTO rule,
                                          Map<Long, DistUser> commissionUserIndex) {
        if (rule == null) {
            return;
        }
        for (DistAccessoryOrder order : accessoryOrderService.list()) {
            if (order.getUserId() != null && order.getPayAmount() != null
                && order.getPayAmount().compareTo(BigDecimal.ZERO) > 0
                && order.getPaidAt() != null && order.getOrderStatus() != null
                && !AccessoryOrderStatus.WAIT_PAY.getCode().equals(order.getOrderStatus())
                && !AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())) {
                syncBusinessCommission("accessory", "accessory_order_commission", order.getId(),
                    order.getOrderNo(), order.getUserId(), yuanToCents(order.getPayAmount()),
                    order.getPaidAt() == null ? DateUtils.toLocalDateTime(order.getUpdateTime()) : order.getPaidAt(),
                    rule, commissionUserIndex);
            }
        }
    }

    private void syncChargingCommissions(CommissionBusinessRuleDTO rule,
                                         Map<Long, DistUser> commissionUserIndex) {
        if (rule == null) {
            return;
        }
        for (DistChargingOrder order : chargingOrderService.list()) {
            if (order.getUserId() != null && order.getTotalAmount() != null
                && order.getOrderStatus() != null && order.getPayStatus() != null
                && order.getOrderStatus().getCode() == 2 && order.getPayStatus().getCode() == 1) {
                syncBusinessCommission("charging", "charging_order_commission", order.getId(),
                    order.getOrderNo(), order.getUserId(), yuanToCents(order.getTotalAmount()),
                    order.getPayTime() == null ? DateUtils.toLocalDateTime(order.getCreateTime()) : order.getPayTime(),
                    rule, commissionUserIndex);
            }
        }
    }

    private void syncAfterSaleCommissions(CommissionBusinessRuleDTO rule,
                                          Map<Long, DistUser> commissionUserIndex) {
        if (rule == null) {
            return;
        }
        for (DistMaintenanceOrder order : maintenanceOrderService.list()) {
            if (order.getUserId() != null && order.getTotalAmount() != null
                && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0
                && "3".equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())) {
                syncBusinessCommission("after_sale", "maintenance_order_commission", order.getId(),
                    order.getOrderNo(), order.getUserId(), yuanToCents(order.getTotalAmount()),
                    order.getFinishTime() == null ? DateUtils.toLocalDateTime(order.getUpdateTime()) : order.getFinishTime(),
                    rule, commissionUserIndex);
            }
        }
        for (DistRescueOrder order : rescueOrderService.list()) {
            if (order.getUserId() != null && order.getTotalAmount() != null
                && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0
                && "3".equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())) {
                syncBusinessCommission("after_sale", "rescue_order_commission", order.getId(),
                    order.getOrderNo(), order.getUserId(), yuanToCents(order.getTotalAmount()),
                    order.getFinishTime() == null ? DateUtils.toLocalDateTime(order.getCreateTime()) : order.getFinishTime(),
                    rule, commissionUserIndex);
            }
        }
    }

    /** 保险仅在已支付且已生效/到期的有效保单按实收保费参与分销链路计算。 */
    private void syncInsuranceCommissions(CommissionBusinessRuleDTO rule,
                                          Map<Long, DistUser> commissionUserIndex) {
        if (rule == null) {
            return;
        }
        List<CarInsurancePolicy> policies = insurancePolicyMapper.selectList(
            new LambdaQueryWrapper<CarInsurancePolicy>()
                .in(CarInsurancePolicy::getStatus, "effective", "expired")
                .eq(CarInsurancePolicy::getPayStatus, "1"));
        List<Long> orderIds = policies.stream().map(CarInsurancePolicy::getOrderId)
            .filter(java.util.Objects::nonNull).distinct().toList();
        if (orderIds.isEmpty()) {
            return;
        }
        Map<Long, CarOrder> orderIndex = carOrderService.listByIds(orderIds).stream()
            .collect(Collectors.toMap(CarOrder::getId, Function.identity()));
        for (CarInsurancePolicy policy : policies) {
            CarOrder order = orderIndex.get(policy.getOrderId());
            if (order == null || order.getCancelledTime() != null || order.getUserId() == null || policy.getPremiumCents() == null
                || policy.getPremiumCents() <= 0) {
                continue;
            }
            syncBusinessCommission("insurance", "insurance_policy_commission", policy.getId(),
                policy.getPolicyNo(), order.getUserId(), policy.getPremiumCents(), policy.getPaidTime(),
                rule, commissionUserIndex);
        }
    }

    private void syncBusinessCommission(String businessType, String sourceType, Long sourceId,
                                        String sourceNo, Long userId, long amountCents,
                                        LocalDateTime occurredTime, CommissionBusinessRuleDTO rule,
                                        Map<Long, DistUser> commissionUserIndex) {
        if (amountCents <= 0) {
            return;
        }
        for (Map.Entry<DistUserLevel, DistUser> entry
            : resolveCommissionChain(userId, commissionUserIndex).entrySet()) {
            BigDecimal rate = resolveRate(rule.getLevelRates(), entry.getKey());
            long commission = calculateCommission(amountCents, rate);
            if (commission <= 0) {
                continue;
            }
            DistUser beneficiary = entry.getValue();
            if (Set.of(DistUserLevel.DISTRICT_AGENT, DistUserLevel.CITY_AGENT, DistUserLevel.PROVINCE_AGENT).contains(entry.getKey())) {
                DistBusinessAttributionSnapshotServiceImpl.AttributionNode node = new DistBusinessAttributionSnapshotServiceImpl.AttributionNode();
                node.setLevelKey(entry.getKey().name().toLowerCase().replace("_agent", ""));
                node.setBeneficiaryUserId(beneficiary.getId());
                node.setBeneficiaryStoreId(beneficiary.getStoreId());
                node.setEligible(true);
                financeComplianceService.upsertRegionalAllocation(businessType, sourceType, sourceId, sourceNo, node,
                    DistUserDisplayUtils.displayName(beneficiary), commission, occurredTime, "LEGACY-RATE",
                    commissionSnapshot(rate, entry.getKey(), amountCents));
                continue;
            }
            upsertSourceLedger(TYPE_COMMISSION, businessType, sourceType, sourceId, sourceNo,
                beneficiary.getId(), DistUserDisplayUtils.displayName(beneficiary), beneficiary.getStoreId(), commission,
                STATUS_AVAILABLE, occurredTime, occurredTime,
                commissionSnapshot(rate, entry.getKey(), amountCents));
        }
    }

    /** 将已交付新车按当前规则拆成各实际层级受益人的佣金台账。 */
    private void syncDeliveredOrderCommissions(List<CarOrder> orders,
                                               Map<Long, DistUser> commissionUserIndex) {
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        CommissionBusinessRuleDTO rule = config.getBusinessRules().stream()
            .filter(item -> "new_car".equals(item.getBusinessType()) && Boolean.TRUE.equals(item.getEnabled()))
            .findFirst().orElse(null);
        if (rule == null) {
            return;
        }
        CommissionLevelRateDTO rates = rule.getLevelRates();
        for (CarOrder order : orders) {
            if (Boolean.FALSE.equals(order.getCommissionEligible())
                || !"new_car".equals(order.getOrderType()) || order.getDeliveredTime() == null
                || order.getTotalAmount() == null || order.getTotalAmount() <= 0 || order.getUserId() == null) {
                continue;
            }
            for (Map.Entry<DistUserLevel, DistUser> entry
                : resolveCommissionChain(order.getUserId(), commissionUserIndex).entrySet()) {
                BigDecimal rate = resolveRate(rates, entry.getKey());
                long amount = calculateCommission(order.getTotalAmount(), rate);
                if (amount <= 0) {
                    continue;
                }
                DistUser beneficiary = entry.getValue();
                upsertSourceLedger(TYPE_COMMISSION, "new_car", "car_order_commission",
                    order.getId(), order.getOrderNo(), beneficiary.getId(), DistUserDisplayUtils.displayName(beneficiary),
                    beneficiary.getStoreId(), amount, STATUS_AVAILABLE, order.getDeliveredTime(),
                    order.getDeliveredTime(),
                    commissionSnapshot(rate, entry.getKey(), order.getTotalAmount()));
            }
        }
    }

    /** 沿父链向上查找各层级，重复层级保留距离业务用户最近的实际归属人。 */
    private Map<DistUserLevel, DistUser> resolveCommissionChain(Long userId,
                                                                Map<Long, DistUser> userIndex) {
        Map<DistUserLevel, DistUser> chain = new LinkedHashMap<>();
        DistUser current = userIndex.get(userId);
        int maxDepth = 12;
        while (current != null && maxDepth-- > 0) {
            if (current.getLevel() != null) {
                chain.putIfAbsent(current.getLevel(), current);
            }
            current = current.getParentId() == null ? null : userIndex.get(current.getParentId());
        }
        return chain;
    }

    private BigDecimal resolveRate(CommissionLevelRateDTO rates, DistUserLevel level) {
        if (rates == null || level == null) {
            return BigDecimal.ZERO;
        }
        return switch (level) {
            case SALESMAN -> rates.getSalesmanRate();
            case STORE -> rates.getStoreRate();
            case DISTRICT_AGENT -> rates.getDistrictRate();
            case CITY_AGENT -> rates.getCityRate();
            case PROVINCE_AGENT -> rates.getProvinceRate();
            // 总部可能没有 dist_user 归属，不能生成没有实际受益人的现金台账。
            default -> BigDecimal.ZERO;
        };
    }

    private long calculateCommission(Long totalAmountCents, BigDecimal rate) {
        if (totalAmountCents == null || rate == null || rate.compareTo(BigDecimal.ZERO) <= 0) {
            return 0L;
        }
        return BigDecimal.valueOf(totalAmountCents).multiply(rate)
            .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValue();
    }

    private long yuanToCents(BigDecimal amount) {
        return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    /** 冻结佣金比例和计算基数，历史台账不再依赖可变化的订单与规则。 */
    private String commissionSnapshot(BigDecimal rate, DistUserLevel level,
                                      long commissionBaseAmountCents) {
        return "{\"ratePercent\":\"" + rate + "\",\"roleLevel\":" + level.getCode()
            + ",\"commissionBaseAmountCents\":" + commissionBaseAmountCents + "}";
    }

    private void upsertSourceLedger(String ledgerType, String businessType, String sourceType,
                                    Long sourceId, String sourceNo, Long beneficiaryId,
                                    String beneficiaryName, Long storeId, Long amount, String status,
                                    LocalDateTime occurredTime, LocalDateTime availableTime) {
        upsertSourceLedger(ledgerType, businessType, sourceType, sourceId, sourceNo,
            beneficiaryId, beneficiaryName, storeId, amount, status, occurredTime, availableTime, null);
    }

    private void upsertSourceLedger(String ledgerType, String businessType, String sourceType,
                                    Long sourceId, String sourceNo, Long beneficiaryId,
                                    String beneficiaryName, Long storeId, Long amount, String status,
                                    LocalDateTime occurredTime, LocalDateTime availableTime,
                                    String snapshotJson) {
        DistFinanceLedger existing = ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getLedgerType, ledgerType)
            .eq(DistFinanceLedger::getSourceType, sourceType)
            .eq(DistFinanceLedger::getSourceId, sourceId)
            .eq(DistFinanceLedger::getBeneficiaryUserId, beneficiaryId));
        if (existing != null) {
            // 已进入结算或提现流程的状态由财务动作维护；佣金台账还需冻结首次规则快照。
            if (!sourceType.endsWith("_commission")
                && (STATUS_PENDING.equals(existing.getLedgerStatus())
                || STATUS_AVAILABLE.equals(existing.getLedgerStatus()))) {
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, existing.getId())
                    .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE)
                    .set(DistFinanceLedger::getAmountCents, amount)
                    .set(DistFinanceLedger::getLedgerStatus, status)
                    .set(DistFinanceLedger::getAvailableTime, availableTime)
                    .set(DistFinanceLedger::getSnapshotJson, snapshotJson));
            }
            return;
        }

        DistFinanceLedger ledger = new DistFinanceLedger();
        ledger.setLedgerNo("FL" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        ledger.setLedgerType(ledgerType);
        ledger.setBusinessType(StringUtils.isEmpty(businessType) ? "other" : businessType);
        ledger.setSourceType(sourceType);
        ledger.setSourceId(sourceId);
        ledger.setSourceNo(sourceNo);
        ledger.setBeneficiaryUserId(beneficiaryId);
        ledger.setBeneficiaryName(beneficiaryName);
        ledger.setStoreId(storeId);
        ledger.setAmountCents(amount);
        ledger.setLedgerStatus(status);
        ledger.setOccurredTime(occurredTime == null ? LocalDateTime.now() : occurredTime);
        ledger.setAvailableTime(availableTime);
        ledger.setSnapshotJson(snapshotJson);
        ledger.setCreateBy("finance-sync");
        try {
            ledgerMapper.insert(ledger);
        } catch (DuplicateKeyException exception) {
            // 定时任务与人工同步并发时唯一索引已保证幂等，另一事务成功落账即可。
        }
    }

    private void updateLedgerStatus(Long ledgerId, String status) {
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledgerId)
            .set(DistFinanceLedger::getLedgerStatus, status));
    }

    private Map<Long, DistUser> loadUsers(List<Long> ids) {
        List<Long> userIds = ids == null ? List.of() : ids.stream()
            .filter(java.util.Objects::nonNull).distinct().toList();
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return distUserService.listByIds(userIds).stream()
            .collect(Collectors.toMap(DistUser::getId, Function.identity()));
    }

    private String normalizeIncomeStatus(String status) {
        if (STATUS_SETTLED.equals(status)) {
            return STATUS_SETTLED;
        }
        return STATUS_AVAILABLE.equals(status) ? STATUS_AVAILABLE : STATUS_PENDING;
    }
}
