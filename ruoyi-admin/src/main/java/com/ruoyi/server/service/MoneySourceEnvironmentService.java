package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

/** 资金环境来自收款证据，不能来自当前部署环境、订单支付时间或财务人工确认状态。 */
@Service
@RequiredArgsConstructor
public class MoneySourceEnvironmentService {
    private final PaymentTransactionMapper payments;
    private final DistFinanceLedgerMapper ledgers;
    private final DistReferralIncomeDetailMapper referrals;
    private final DistIncomeAllocationMapper allocations;
    private final DistDividendBatchItemMapper dividendItems;
    private final CarInsurancePolicyMapper policies;

    public String resolve(String sourceType, Long sourceId) {
        return resolve(sourceType, sourceId, new Context(new HashSet<>(), false), 0);
    }

    /** 来源环境保留历史属性；退款中/已退款的收款不能作为新出款的资格证据。 */
    public String resolveForPayout(String sourceType, Long sourceId) {
        return resolve(sourceType, sourceId, new Context(new HashSet<>(), true), 0);
    }

    public record PayoutEvidence(String environment, List<Long> paymentTransactionIds) { }

    /** 资格和原收款 ID 一次追溯，供出款尝试事务保存不可丢失的退款互锁关联。 */
    public PayoutEvidence evidenceForPayout(String sourceType, Long sourceId) {
        Context context = new Context(new HashSet<>(), true);
        String environment = resolve(sourceType, sourceId, context, 0);
        if (environment == null || context.paymentIds().isEmpty()
            || context.paymentIds().stream().anyMatch(id -> id == null || id <= 0)) {
            return new PayoutEvidence(null, List.of());
        }
        return new PayoutEvidence(environment, context.paymentIds().stream().sorted().toList());
    }

    private record Context(Set<String> path, boolean forPayout, Set<Long> paymentIds) {
        Context(Set<String> path, boolean forPayout) { this(path, forPayout, new HashSet<>()); }
    }

    public void stampNew(DistFinanceLedger ledger) {
        ledger.setMoneyEnvironment(resolve(ledger.getSourceType(), ledger.getSourceId()));
    }

    /** 下单时尚无收款，后续交付/收益同步可以按证据补记；从不把已标记测试资金提升成正式。 */
    public void refreshUnknown(DistFinanceLedger ledger) {
        if (ledger == null || ledger.getId() == null || ledger.getMoneyEnvironment() != null) return;
        String environment = resolve(ledger.getSourceType(), ledger.getSourceId());
        if (environment != null && ledgers.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledger.getId()).isNull(DistFinanceLedger::getMoneyEnvironment)
            .set(DistFinanceLedger::getMoneyEnvironment, environment)) == 1) ledger.setMoneyEnvironment(environment);
    }

    private String resolve(String sourceType, Long sourceId, Context context, int depth) {
        if (sourceType == null || sourceId == null || sourceId <= 0 || depth > 24) return null;
        String key = sourceType + ":" + sourceId;
        if (!context.path().add(key)) return null; // 历史脏数据或人工调整循环不能被推断成正式来源。
        try {
            return switch (sourceType) {
                case "car_order_commission", "car_order_service_fee", "car_order_salesman_reward" -> car(sourceId, context);
                case "accessory_order_commission", "accessory_order" -> payment(List.of("ACCESSORY_ORDER"), sourceId, context);
                case "charging_order_commission", "charging_order" -> payment(List.of("CHARGING_ORDER"), sourceId, context);
                case "maintenance_order_commission", "maintenance_order" -> payment(List.of("MAINTENANCE_ORDER"), sourceId, context);
                case "rescue_order_commission", "rescue_order" -> payment(List.of("RESCUE_ORDER"), sourceId, context);
                case "insurance_policy_commission", "insurance_policy", "car_insurance_policy" -> insurance(sourceId, context);
                case "referral_income" -> {
                    DistReferralIncomeDetail income = referrals.selectById(sourceId);
                    yield income == null || income.getOrderId() == null ? null : car(income.getOrderId(), context);
                }
                case "income_allocation", "income_allocation_recovery" -> allocation(allocations.selectById(sourceId), context, depth);
                case "monthly_agent_dividend" -> dividend(sourceId, context, depth);
                case "manual_adjustment", "manual_recovery", "free_car_commission_recovery" -> {
                    DistFinanceLedger original = ledgers.selectById(sourceId);
                    if (original == null) yield null;
                    String proof = resolve(original.getSourceType(), original.getSourceId(), context, depth + 1);
                    // 已保存的测试/混合来源不能因后来删除原支付或调整来源而提升成正式。
                    yield combine(Arrays.asList(original.getMoneyEnvironment(), proof));
                }
                default -> null; // 无对应支付来源的奖励/线下历史单据，需要另行核实资金证据。
            };
        } finally { context.path().remove(key); }
    }

    private String car(Long id, Context context) {
        if (id == null || id <= 0) return null;
        // 定金与尾款属于同一购车资金来源；不得只选择最近一次正式尾款而遗漏旧沙箱定金。
        return payment(List.of("CAR_ORDER", "CAR_DEPOSIT", "CAR_FINAL_PAYMENT"), id, context);
    }

    private String insurance(Long id, Context context) {
        CarInsurancePolicy policy = policies.selectById(id);
        if (policy == null) return null;
        return "car_final_payment".equals(policy.getPaymentSource()) ? car(policy.getOrderId(), context)
            : payment(List.of("INSURANCE_POLICY"), id, context);
    }

    private String allocation(DistIncomeAllocation allocation, Context context, int depth) {
        if (allocation == null || allocation.getOrderId() == null) return null;
        String source = allocation.getSourceType();
        if (source == null || "car_order".equals(source)) source = "car_order_commission";
        return resolve(source, allocation.getOrderId(), context, depth + 1);
    }

    private String dividend(Long itemId, Context context, int depth) {
        DistDividendBatchItem item = dividendItems.selectById(itemId);
        if (item == null || item.getBatchId() == null || item.getAllocationCount() == null || item.getAllocationCount() <= 0) return null;
        List<DistIncomeAllocation> sources = allocations.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getBatchItemId, itemId).eq(DistIncomeAllocation::getBatchId, item.getBatchId()));
        if (sources == null || sources.size() != item.getAllocationCount()
            || sources.stream().anyMatch(a -> !Objects.equals(a.getBeneficiaryUserId(), item.getBeneficiaryUserId()))) return null;
        // 汇总项逐笔核验，任何来源缺失都不能因其他正式订单存在而得到正式标签。
        return combine(sources.stream().map(a -> allocation(a, context, depth)).toList());
    }

    private String payment(List<String> businessTypes, Long id, Context context) {
        LambdaQueryWrapper<PaymentTransaction> query = new LambdaQueryWrapper<PaymentTransaction>()
            .in(PaymentTransaction::getBizType, businessTypes).eq(PaymentTransaction::getBizId, id)
            .in(PaymentTransaction::getStatus, "PAID", "REFUNDING", "REFUNDED")
            .orderByAsc(PaymentTransaction::getId);
        // 授权/提交尝试的事务中使用当前读，避免可重复读快照遗漏刚提交的退款状态。
        if (context.forPayout() && org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            query.last("FOR UPDATE");
        }
        List<PaymentTransaction> facts = payments.selectList(query);
        if (facts == null || facts.isEmpty()) return null;
        List<String> environments = new ArrayList<>();
        for (PaymentTransaction fact : facts) {
            if (context.forPayout() && !"PAID".equals(fact.getStatus())) return null;
            if (fact.getAmountCents() != null && fact.getAmountCents() == 0 && "internal".equals(fact.getPaymentEnvironment())) continue;
            if (context.forPayout()) context.paymentIds().add(fact.getId());
            environments.add(classify(fact));
        }
        return combine(environments);
    }

    private String classify(PaymentTransaction fact) {
        if (fact.getStatus() == null || !Set.of("PAID", "REFUNDING", "REFUNDED").contains(fact.getStatus())
            || fact.getPaidTime() == null || fact.getAmountCents() == null || fact.getAmountCents() <= 0) return null;
        String environment = fact.getPaymentEnvironment();
        if ("mock".equals(environment) || "alipay_sandbox".equals(environment)) return "test";
        String method = "alipay_prod".equals(environment) ? "alipay" : "wechat_prod".equals(environment) ? "wechat" : null;
        if (method == null || !method.equals(fact.getPaymentMethod()) || !Boolean.TRUE.equals(fact.getBusinessSettled())
            || blank(fact.getChannelTradeNo()) || blank(fact.getChannelProfileId()) || blank(fact.getMerchantIdSnapshot())
            || blank(fact.getAppIdSnapshot())) return null;
        return "production";
    }

    private boolean blank(String value) { return value == null || value.isBlank(); }

    static String combine(List<String> values) {
        if (values == null || values.isEmpty() || values.stream().anyMatch(Objects::isNull)) return null;
        Set<String> distinct = new HashSet<>(values);
        if (distinct.contains("mixed") || distinct.size() > 1) return "mixed";
        String value = distinct.iterator().next();
        return Set.of("test", "production").contains(value) ? value : null;
    }
}
