package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAgentActivation;
import com.ruoyi.backend.entity.domain.DistAgentReminder;
import com.ruoyi.backend.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.domain.DistEquityValuation;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistOpsWarningRecord;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.dto.AgentReminderCreateDTO;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.mapper.DistAgentReminderMapper;
import com.ruoyi.backend.mapper.DistBusinessAttributionSnapshotMapper;
import com.ruoyi.backend.mapper.DistEquityGrantMapper;
import com.ruoyi.backend.mapper.DistEquityValuationMapper;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistOpsWarningRecordMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 代理 APP 专用查询门面；所有经营数据先通过分公司树确定辖区边界。 */
@Service
@RequiredArgsConstructor
public class AppAgentService {
    private final AgentActivationService activationService;
    private final AgentCompanyScopeService scopeService;
    private final IDistContractSignRecordService contractService;
    private final DistOrderMapper orderMapper;
    private final DistBusinessAttributionSnapshotMapper attributionMapper;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistReferralRecordMapper referralMapper;
    private final DistEquityGrantMapper equityMapper;
    private final DistEquityValuationMapper valuationMapper;
    private final DistOpsWarningRecordMapper warningMapper;
    private final DistAgentReminderMapper reminderMapper;
    private final DistUserMapper userMapper;
    private final CarFinanceCaseMapper financeCaseMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final CarOrderLicenseMapper licenseMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;

    public Map<String, Object> context(Long userId) {
        DistUser user = activationService.requireAgent(userId);
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, false);
        DistAgentActivation activation = activationService.getByUserId(userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", user.getId());
        result.put("name", user.getRealName() == null ? user.getUsername() : user.getRealName());
        result.put("roleType", user.getRoleType().getCode());
        result.put("agentLevel", scope.getCompany().getCompanyType());
        result.put("agentLevelName", levelName(scope.getCompany().getCompanyType()));
        result.put("companyId", scope.getCompany().getId());
        result.put("companyName", scope.getCompany().getCompanyName());
        result.put("regionText", regionText(scope.getCompany()));
        result.put("activationStatus", activation == null ? AgentActivationService.PREPARING : activation.getActivationStatus());
        result.put("effective", activation != null && AgentActivationService.EFFECTIVE.equals(activation.getActivationStatus()));
        result.put("refreshIntervalSeconds", 60);
        result.put("permissions", List.of("area:view", "direct:view", "direct:remind", "income:view", "report:export"));
        return result;
    }

    public Map<String, Object> onboarding(Long userId) {
        return activationService.buildOnboarding(userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public Object prepareContract(Long userId) {
        activationService.ensurePreparing(userId);
        Object detail = contractService.prepareRegionOperationContract(userId);
        return detail;
    }

    public Map<String, Object> dashboard(Long userId) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, true);
        Set<Long> stores = scope.getStoreIds();
        LocalDateTime today = LocalDateTime.of(LocalDate.now(), LocalTime.MIN);
        LocalDateTime month = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        long todayOrders = countOrders(stores, today);
        List<CarOrder> monthOrders = listOrders(stores, month);
        long monthCompleted = monthOrders.stream().filter(item -> item.getDeliveredTime() != null).count();
        long monthGmv = monthOrders.stream().map(CarOrder::getTotalAmount).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        long warningCount = countWarnings(stores);
        Map<String, Long> businessCounts = new LinkedHashMap<>();
        for (String type : List.of("new_car", "finance", "insurance", "license", "accessory", "charging", "after_sale")) {
            businessCounts.put(type, countAttribution(stores, type));
        }
        if (!stores.isEmpty()) {
            List<Long> areaOrderIds = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                .select(CarOrder::getId).in(CarOrder::getStoreId, stores)).stream().map(CarOrder::getId).toList();
            businessCounts.put("new_car", (long) areaOrderIds.size());
            if (!areaOrderIds.isEmpty()) {
                businessCounts.put("finance", financeCaseMapper.selectCount(new LambdaQueryWrapper<CarFinanceCase>().in(CarFinanceCase::getOrderId, areaOrderIds)));
                businessCounts.put("insurance", insurancePolicyMapper.selectCount(new LambdaQueryWrapper<CarInsurancePolicy>().in(CarInsurancePolicy::getOrderId, areaOrderIds)));
                businessCounts.put("license", licenseMapper.selectCount(new LambdaQueryWrapper<CarOrderLicense>().in(CarOrderLicense::getOrderId, areaOrderIds)));
            }
            businessCounts.put("accessory", accessoryOrderMapper.selectCount(new LambdaQueryWrapper<DistAccessoryOrder>().in(DistAccessoryOrder::getStoreId, stores)));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todayOrders", todayOrders);
        result.put("monthCompletedOrders", monthCompleted);
        result.put("monthGmvCents", monthGmv);
        result.put("directCompanyCount", scope.getDirectCompanies().size());
        result.put("areaCompanyCount", scope.getCompanyIds().size());
        result.put("areaStoreCount", stores.size());
        result.put("warningCount", warningCount);
        result.put("businessCounts", businessCounts);
        result.put("refreshedAt", LocalDateTime.now());
        return result;
    }

    public Page<Map<String, Object>> businessOrders(Long userId, String businessType, String status,
                                                     Boolean abnormal, Integer current, Integer size) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, true);
        List<Long> stores = new ArrayList<>(scope.getStoreIds());
        Page<Map<String, Object>> result = new Page<>(page(current), size(size));
        if (stores.isEmpty()) return result;
        if ("all".equals(businessType)) {
            return allBusinessOrders(stores, result);
        }
        if (businessType == null || businessType.isBlank() || "new_car".equals(businessType)) {
            Page<CarOrder> source = orderMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<CarOrder>()
                    .in(CarOrder::getStoreId, stores)
                    .eq(status != null && !status.isBlank(), CarOrder::getPurchaseStage, status)
                    .orderByDesc(CarOrder::getCreateTime));
            result.setTotal(source.getTotal());
            result.setRecords(source.getRecords().stream().map(this::orderCard).toList());
            return result;
        }
        List<Long> orderIds = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getId).in(CarOrder::getStoreId, stores)).stream().map(CarOrder::getId).toList();
        if ("finance".equals(businessType)) {
            if (orderIds.isEmpty()) return result;
            Page<CarFinanceCase> source = financeCaseMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<CarFinanceCase>().in(CarFinanceCase::getOrderId, orderIds)
                    .eq(status != null && !status.isBlank(), CarFinanceCase::getStatus, status)
                    .orderByDesc(CarFinanceCase::getUpdateTime));
            result.setTotal(source.getTotal()); result.setRecords(source.getRecords().stream().map(this::financeCard).toList()); return result;
        }
        if ("insurance".equals(businessType)) {
            if (orderIds.isEmpty()) return result;
            Page<CarInsurancePolicy> source = insurancePolicyMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<CarInsurancePolicy>().in(CarInsurancePolicy::getOrderId, orderIds)
                    .eq(status != null && !status.isBlank(), CarInsurancePolicy::getStatus, status)
                    .orderByDesc(CarInsurancePolicy::getUpdateTime));
            result.setTotal(source.getTotal()); result.setRecords(source.getRecords().stream().map(this::insuranceCard).toList()); return result;
        }
        if ("license".equals(businessType)) {
            if (orderIds.isEmpty()) return result;
            Page<CarOrderLicense> source = licenseMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<CarOrderLicense>().in(CarOrderLicense::getOrderId, orderIds)
                    .eq(status != null && !status.isBlank(), CarOrderLicense::getLicenseStatus, status)
                    .orderByDesc(CarOrderLicense::getUpdateTime));
            result.setTotal(source.getTotal()); result.setRecords(source.getRecords().stream().map(this::licenseCard).toList()); return result;
        }
        if ("accessory".equals(businessType)) {
            Page<DistAccessoryOrder> source = accessoryOrderMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<DistAccessoryOrder>().in(DistAccessoryOrder::getStoreId, stores)
                    .eq(status != null && !status.isBlank(), DistAccessoryOrder::getOrderStatus, status)
                    .orderByDesc(DistAccessoryOrder::getUpdateTime));
            result.setTotal(source.getTotal()); result.setRecords(source.getRecords().stream().map(this::accessoryCard).toList()); return result;
        }
        Page<DistBusinessAttributionSnapshot> source = attributionMapper.selectPage(
            new Page<>(result.getCurrent(), result.getSize()),
            new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
                .eq(DistBusinessAttributionSnapshot::getBusinessType, businessType)
                .in(DistBusinessAttributionSnapshot::getStoreId, stores)
                .orderByDesc(DistBusinessAttributionSnapshot::getCreateTime));
        result.setTotal(source.getTotal());
        result.setRecords(source.getRecords().stream().map(this::businessCard).toList());
        return result;
    }

    /** 聚合页只返回代理可见的七类业务卡片；详情仍按 businessType 回到各自业务表校验。 */
    private Page<Map<String, Object>> allBusinessOrders(List<Long> stores, Page<Map<String, Object>> page) {
        List<Map<String, Object>> cards = new ArrayList<>();
        List<CarOrder> orders = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>().in(CarOrder::getStoreId, stores));
        List<Long> orderIds = orders.stream().map(CarOrder::getId).toList();
        cards.addAll(orders.stream().map(this::orderCard).toList());
        if (!orderIds.isEmpty()) {
            cards.addAll(financeCaseMapper.selectList(new LambdaQueryWrapper<CarFinanceCase>().in(CarFinanceCase::getOrderId, orderIds)).stream().map(this::financeCard).toList());
            cards.addAll(insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>().in(CarInsurancePolicy::getOrderId, orderIds)).stream().map(this::insuranceCard).toList());
            cards.addAll(licenseMapper.selectList(new LambdaQueryWrapper<CarOrderLicense>().in(CarOrderLicense::getOrderId, orderIds)).stream().map(this::licenseCard).toList());
        }
        cards.addAll(accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>().in(DistAccessoryOrder::getStoreId, stores)).stream().map(this::accessoryCard).toList());
        cards.addAll(attributionMapper.selectList(new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
            .in(DistBusinessAttributionSnapshot::getStoreId, stores)
            .in(DistBusinessAttributionSnapshot::getBusinessType, List.of("charging", "after_sale")))
            .stream().map(this::businessCard).toList());
        cards.sort((left, right) -> Long.compare(cardCreatedAt(right), cardCreatedAt(left)));
        long from = (page.getCurrent() - 1) * page.getSize();
        page.setTotal(cards.size());
        page.setRecords(from >= cards.size() ? List.of() : cards.subList((int) from, (int) Math.min(from + page.getSize(), cards.size())));
        return page;
    }

    private long cardCreatedAt(Map<String, Object> card) {
        Object value = card.get("createdAt");
        if (value instanceof java.util.Date date) return date.getTime();
        if (value instanceof LocalDateTime time) {
            return time.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        return 0L;
    }

    public Map<String, Object> businessDetail(Long userId, String businessType, Long id) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, true);
        if ("new_car".equals(businessType)) {
            CarOrder order = orderMapper.selectById(id);
            if (order == null || order.getStoreId() == null || !scope.getStoreIds().contains(order.getStoreId())) {
                throw new com.ruoyi.common.exception.ServiceException("该订单不在当前代理辖区内");
            }
            Map<String, Object> result = orderCard(order);
            result.put("timeline", orderTimeline(order));
            result.put("loanMaterialPolicy", "status_only");
            return result;
        }
        if ("finance".equals(businessType)) {
            CarFinanceCase item = financeCaseMapper.selectById(id);
            CarOrder order = item == null ? null : orderMapper.selectById(item.getOrderId());
            assertScopedOrder(scope, order);
            Map<String, Object> result = financeCard(item);
            result.put("timeline", timeline(item.getSubmittedTime(), "已提交金融申请", item.getApprovedTime(), "金融审核完成", item.getFundedTime(), "已放款"));
            result.put("materialCompleteness", item.getSubmittedTime() == null ? "incomplete" : "submitted");
            result.put("rejectionReason", Objects.toString(item.getRejectionReason(), ""));
            result.put("sensitiveMaterialVisible", false); return result;
        }
        if ("insurance".equals(businessType)) {
            CarInsurancePolicy item = insurancePolicyMapper.selectById(id);
            CarOrder order = item == null ? null : orderMapper.selectById(item.getOrderId()); assertScopedOrder(scope, order);
            Map<String, Object> result = insuranceCard(item);
            result.put("timeline", timeline(item.getPaidTime(), "保费已支付", item.getEffectiveDate() == null ? null : item.getEffectiveDate().atStartOfDay(), "保单已生效", null, ""));
            return result;
        }
        if ("license".equals(businessType)) {
            CarOrderLicense item = licenseMapper.selectById(id);
            CarOrder order = item == null ? null : orderMapper.selectById(item.getOrderId()); assertScopedOrder(scope, order);
            Map<String, Object> result = licenseCard(item);
            result.put("timeline", timeline(item.getOwnerSelectionSubmittedTime(), "车主选号已提交", item.getArchiveTime(), "牌证资料已归档", item.getCompletedTime(), "上牌已完成"));
            result.put("materialStatus", item.getMaterialStatus()); result.put("rejectionReason", Objects.toString(item.getMaterialRemark(), "")); return result;
        }
        if ("accessory".equals(businessType)) {
            DistAccessoryOrder item = accessoryOrderMapper.selectById(id);
            if (item == null || item.getStoreId() == null || !scope.getStoreIds().contains(item.getStoreId())) throw new com.ruoyi.common.exception.ServiceException("该业务不在当前代理辖区内");
            Map<String, Object> result = accessoryCard(item);
            result.put("timeline", timeline(item.getPaidAt(), "配件已支付", item.getShippedAt(), "配件已发货", item.getCompletedAt(), "配件订单已完成")); return result;
        }
        DistBusinessAttributionSnapshot snapshot = attributionMapper.selectById(id);
        if (snapshot == null || snapshot.getStoreId() == null || !scope.getStoreIds().contains(snapshot.getStoreId())) {
            throw new com.ruoyi.common.exception.ServiceException("该业务不在当前代理辖区内");
        }
        Map<String, Object> result = businessCard(snapshot);
        result.put("timeline", List.of(Map.of("name", "业务已创建", "time", snapshot.getCreateTime())));
        result.put("sensitiveMaterialVisible", false);
        return result;
    }

    public Map<String, Object> teamSummary(Long userId) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, true);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("directCount", scope.getDirectCompanies().size());
        result.put("areaCompanyCount", scope.getCompanyIds().size());
        result.put("areaStoreCount", scope.getStoreIds().size());
        result.put("areaOrderCount", countOrders(scope.getStoreIds(), null));
        return result;
    }

    public List<Map<String, Object>> directTeam(Long userId, String keyword) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, true);
        List<DistUser> representatives = scopeService.listDirectRepresentatives(scope);
        Map<Long, DistUser> byCompany = new LinkedHashMap<>();
        representatives.forEach(item -> byCompany.putIfAbsent(item.getCompanyId(), item));
        return scope.getDirectCompanies().stream()
            .filter(item -> keyword == null || keyword.isBlank() || item.getCompanyName().contains(keyword.trim()))
            .map(item -> directCard(item, byCompany.get(item.getId()))).toList();
    }

    public Map<String, Object> directDetail(Long userId, Long targetUserId) {
        DistUser target = scopeService.requireDirectRepresentative(userId, targetUserId);
        DistCompany company = scopeService.resolve(userId, true).getDirectCompanies().stream()
            .filter(item -> Objects.equals(item.getId(), target.getCompanyId())).findFirst().orElseThrow();
        Map<String, Object> result = directCard(company, target);
        result.put("canRemind", true);
        result.put("canEditAccount", false);
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long remind(Long userId, Long targetUserId, AgentReminderCreateDTO dto) {
        DistUser target = scopeService.requireDirectRepresentative(userId, targetUserId);
        DistAgentReminder reminder = new DistAgentReminder();
        reminder.setSenderUserId(userId);
        reminder.setTargetUserId(targetUserId);
        reminder.setTargetCompanyId(target.getCompanyId());
        reminder.setReminderType(dto.getReminderType());
        reminder.setReminderContent(dto.getReminderContent());
        reminder.setReminderStatus("sent");
        reminder.setCreateBy("agent:" + userId);
        reminderMapper.insert(reminder);
        return reminder.getId();
    }

    public Map<String, Object> incomeSummary(Long userId) {
        activationService.requireEffective(userId);
        List<DistFinanceLedger> records = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, userId));
        long pending = records.stream().filter(item -> "pending".equals(item.getLedgerStatus()))
            .map(DistFinanceLedger::getAmountCents).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        long settled = records.stream().filter(item -> "settled".equals(item.getLedgerStatus()) || "available".equals(item.getLedgerStatus()))
            .map(DistFinanceLedger::getAmountCents).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        long regional = records.stream().filter(item -> item.getLedgerType() != null && item.getLedgerType().contains("commission"))
            .map(DistFinanceLedger::getAmountCents).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        long promotion = records.stream().filter(item -> item.getLedgerType() != null && item.getLedgerType().contains("referral"))
            .map(DistFinanceLedger::getAmountCents).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        return Map.of("pendingCents", pending, "settledCents", settled,
            "regionalCommissionCents", regional, "promotionRewardCents", promotion);
    }

    public Page<DistFinanceLedger> incomeLedgers(Long userId, String status, String type,
                                                  LocalDate start, LocalDate end, Integer current, Integer size) {
        activationService.requireEffective(userId);
        LocalDateTime from = start == null ? null : start.atStartOfDay();
        LocalDateTime to = end == null ? null : end.plusDays(1).atStartOfDay();
        return ledgerMapper.selectPage(new Page<>(page(current), size(size)), new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
            .eq(status != null && !status.isBlank(), DistFinanceLedger::getLedgerStatus, status)
            .eq(type != null && !type.isBlank(), DistFinanceLedger::getLedgerType, type)
            .ge(from != null, DistFinanceLedger::getOccurredTime, from)
            .lt(to != null, DistFinanceLedger::getOccurredTime, to)
            .orderByDesc(DistFinanceLedger::getOccurredTime));
    }

    public Map<String, Object> performance(Long userId, LocalDate start, LocalDate end) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, true);
        LocalDateTime from = (start == null ? LocalDate.now().withDayOfMonth(1) : start).atStartOfDay();
        LocalDateTime to = (end == null ? LocalDate.now() : end).plusDays(1).atStartOfDay();
        List<CarOrder> orders = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .in(!scope.getStoreIds().isEmpty(), CarOrder::getStoreId, scope.getStoreIds())
            .ge(CarOrder::getCreateTime, from).lt(CarOrder::getCreateTime, to));
        long completed = orders.stream().filter(item -> item.getDeliveredTime() != null).count();
        long gmv = orders.stream().map(CarOrder::getTotalAmount).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        long referred = referralMapper.selectCount(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, userId).ge(DistReferralRecord::getCreateTime, from)
            .lt(DistReferralRecord::getCreateTime, to));
        List<Map<String, Object>> trend = new ArrayList<>();
        LocalDate trendStart = to.toLocalDate().minusDays(7);
        for (LocalDate date = trendStart; !date.isAfter(to.toLocalDate().minusDays(1)); date = date.plusDays(1)) {
            LocalDate day = date;
            long count = orders.stream().filter(item -> item.getCreateTime() != null
                && item.getCreateTime().toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate().equals(day)).count();
            trend.add(Map.of("date", day.toString(), "orderCount", count));
        }
        return Map.of("startDate", from.toLocalDate(), "endDate", to.minusDays(1).toLocalDate(),
            "orderCount", orders.size(), "completedOrderCount", completed, "gmvCents", gmv,
            "referralCount", referred, "conversionRate", referred == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(orders.size() * 100.0 / referred).setScale(2, java.math.RoundingMode.HALF_UP),
            "dailyTrend", trend);
    }

    public Map<String, Object> promotion(Long userId) {
        DistUser user = activationService.requireEffective(userId) == null ? null : userMapper.selectById(userId);
        String code = user == null ? "" : Objects.toString(user.getPromotionCode(), "");
        return Map.of("promotionCode", code, "promotionLink", "/pages/common/register?ref=" + code,
            "qrPayload", "agent-referral:" + code, "orderingMode", "owner_self_service");
    }

    public Page<DistReferralRecord> promotionRecords(Long userId, Integer current, Integer size) {
        activationService.requireEffective(userId);
        return referralMapper.selectPage(new Page<>(page(current), size(size)),
            new LambdaQueryWrapper<DistReferralRecord>().eq(DistReferralRecord::getReferrerId, userId)
                .orderByDesc(DistReferralRecord::getCreateTime));
    }

    public Map<String, Object> equitySummary(Long userId) {
        activationService.requireEffective(userId);
        List<DistEquityGrant> grants = equityMapper.selectList(new LambdaQueryWrapper<DistEquityGrant>()
            .eq(DistEquityGrant::getTargetUserId, userId));
        BigDecimal shares = grants.stream().map(DistEquityGrant::getShareQuantity).filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal equity = grants.stream().map(DistEquityGrant::getEquityAmount).filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal options = grants.stream().map(DistEquityGrant::getOptionAmount).filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        DistEquityValuation valuation = valuationMapper.selectOne(new LambdaQueryWrapper<DistEquityValuation>()
            .eq(DistEquityValuation::getEnabled, "1").orderByDesc(DistEquityValuation::getValuationDate)
            .last("LIMIT 1"));
        BigDecimal expected = valuation == null || valuation.getReferenceUnitPrice() == null
            ? BigDecimal.ZERO : shares.multiply(valuation.getReferenceUnitPrice());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("equityAmount", equity);
        result.put("optionAmount", options);
        result.put("shareQuantity", shares);
        result.put("referenceExpectedValue", expected);
        result.put("currency", valuation == null ? "CNY" : valuation.getCurrency());
        result.put("valuationDate", valuation == null ? null : valuation.getValuationDate());
        result.put("disclaimer", "参考估值不构成收益承诺，以正式兑付条件为准");
        return result;
    }

    public Page<DistEquityGrant> equityGrants(Long userId, Integer current, Integer size) {
        activationService.requireEffective(userId);
        return equityMapper.selectPage(new Page<>(page(current), size(size)),
            new LambdaQueryWrapper<DistEquityGrant>().eq(DistEquityGrant::getTargetUserId, userId)
                .orderByDesc(DistEquityGrant::getCreateTime));
    }

    private long countOrders(Set<Long> stores, LocalDateTime from) {
        if (stores.isEmpty()) return 0L;
        return orderMapper.selectCount(new LambdaQueryWrapper<CarOrder>().in(CarOrder::getStoreId, stores)
            .ge(from != null, CarOrder::getCreateTime, from));
    }

    private List<CarOrder> listOrders(Set<Long> stores, LocalDateTime from) {
        if (stores.isEmpty()) return List.of();
        return orderMapper.selectList(new LambdaQueryWrapper<CarOrder>().in(CarOrder::getStoreId, stores)
            .ge(from != null, CarOrder::getCreateTime, from));
    }

    private long countWarnings(Set<Long> stores) {
        if (stores.isEmpty()) return 0L;
        return warningMapper.selectCount(new LambdaQueryWrapper<DistOpsWarningRecord>()
            .in(DistOpsWarningRecord::getStoreId, stores).ne(DistOpsWarningRecord::getWarningStatus, "resolved"));
    }

    private long countAttribution(Set<Long> stores, String type) {
        if (stores.isEmpty()) return 0L;
        return attributionMapper.selectCount(new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
            .eq(DistBusinessAttributionSnapshot::getBusinessType, type)
            .in(DistBusinessAttributionSnapshot::getStoreId, stores));
    }

    private Map<String, Object> orderCard(CarOrder item) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", item.getId());
        result.put("businessType", "new_car");
        result.put("businessNo", item.getOrderNo());
        result.put("storeId", item.getStoreId());
        result.put("paymentType", item.getPaymentType());
        result.put("status", item.getPurchaseStage());
        result.put("orderStatus", item.getOrderStatus());
        result.put("amountCents", item.getTotalAmount());
        result.put("createdAt", item.getCreateTime());
        result.put("updatedAt", item.getUpdateTime());
        return result;
    }

    private Map<String, Object> businessCard(DistBusinessAttributionSnapshot item) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", item.getId());
        result.put("businessType", item.getBusinessType());
        result.put("businessNo", item.getSourceNo());
        result.put("sourceId", item.getSourceId());
        result.put("sourceType", item.getSourceType());
        result.put("storeId", item.getStoreId());
        result.put("status", "processing");
        result.put("createdAt", item.getCreateTime());
        return result;
    }

    private Map<String, Object> financeCard(CarFinanceCase item) {
        Map<String, Object> result = baseBusinessCard(item.getId(), "finance", "FIN-" + item.getId(), item.getStatus(), item.getApprovedAmountCents(), item.getCreateTime(), item.getUpdateTime());
        result.put("orderId", item.getOrderId()); result.put("institutionName", Objects.toString(item.getInstitutionName(), "")); return result;
    }

    private Map<String, Object> insuranceCard(CarInsurancePolicy item) {
        Map<String, Object> result = baseBusinessCard(item.getId(), "insurance", item.getPolicyNo(), item.getStatus(), item.getPremiumCents(), item.getCreateTime(), item.getUpdateTime());
        result.put("orderId", item.getOrderId()); result.put("payStatus", item.getPayStatus()); return result;
    }

    private Map<String, Object> licenseCard(CarOrderLicense item) {
        Map<String, Object> result = baseBusinessCard(item.getId(), "license", Objects.toString(item.getAcceptanceNo(), "LICENSE-" + item.getId()), item.getLicenseStatus(), null, item.getCreateTime(), item.getUpdateTime());
        result.put("orderId", item.getOrderId()); result.put("materialStatus", item.getMaterialStatus()); return result;
    }

    private Map<String, Object> accessoryCard(DistAccessoryOrder item) {
        Long cents = item.getPayAmount() == null ? null : item.getPayAmount().movePointRight(2).longValue();
        Map<String, Object> result = baseBusinessCard(item.getId(), "accessory", item.getOrderNo(), String.valueOf(item.getOrderStatus()), cents, item.getCreateTime(), item.getUpdateTime());
        result.put("storeId", item.getStoreId()); return result;
    }

    private Map<String, Object> baseBusinessCard(Long id, String type, String no, String status, Long amount,
                                                  java.util.Date created, java.util.Date updated) {
        Map<String, Object> result = new LinkedHashMap<>(); result.put("id", id); result.put("businessType", type);
        result.put("businessNo", no); result.put("status", status); result.put("amountCents", amount);
        result.put("createdAt", created); result.put("updatedAt", updated); return result;
    }

    private void assertScopedOrder(AgentCompanyScopeService.Scope scope, CarOrder order) {
        if (order == null || order.getStoreId() == null || !scope.getStoreIds().contains(order.getStoreId())) {
            throw new com.ruoyi.common.exception.ServiceException("该业务不在当前代理辖区内");
        }
    }

    private List<Map<String, Object>> timeline(LocalDateTime first, String firstName,
                                                LocalDateTime second, String secondName,
                                                LocalDateTime third, String thirdName) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (first != null) result.add(Map.of("name", firstName, "time", first));
        if (second != null) result.add(Map.of("name", secondName, "time", second));
        if (third != null) result.add(Map.of("name", thirdName, "time", third)); return result;
    }

    private List<Map<String, Object>> orderTimeline(CarOrder order) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (order.getCreateTime() != null) result.add(Map.of("name", "订单已创建", "time", order.getCreateTime()));
        if (order.getDepositPaidTime() != null) result.add(Map.of("name", "定金已支付", "time", order.getDepositPaidTime()));
        if (order.getContractSignedTime() != null) result.add(Map.of("name", "合同已归档", "time", order.getContractSignedTime()));
        if (order.getFinalPaymentPaidTime() != null) result.add(Map.of("name", "尾款已支付", "time", order.getFinalPaymentPaidTime()));
        if (order.getDeliveredTime() != null) result.add(Map.of("name", "车辆已交付", "time", order.getDeliveredTime()));
        return result;
    }

    private Map<String, Object> directCard(DistCompany company, DistUser representative) {
        Map<String, Object> result = new LinkedHashMap<>();
        Set<Long> stores = scopeService.descendantStoreIds(company.getId());
        result.put("companyId", company.getId());
        result.put("companyName", company.getCompanyName());
        result.put("companyType", company.getCompanyType());
        result.put("regionText", regionText(company));
        result.put("representativeUserId", representative == null ? null : representative.getId());
        result.put("representativeName", representative == null ? "" : representative.getRealName());
        result.put("representativePhone", representative == null ? "" : representative.getPhone());
        result.put("storeCount", stores.size());
        result.put("orderCount", countOrders(stores, null));
        return result;
    }

    private String regionText(DistCompany company) {
        return String.join(" ", List.of(Objects.toString(company.getProvinceName(), ""),
            Objects.toString(company.getCityName(), ""), Objects.toString(company.getDistrictName(), ""))).trim();
    }

    private String levelName(String type) {
        return switch (type) { case "province" -> "省级代理"; case "city" -> "市级代理"; default -> "区县级代理"; };
    }

    private long page(Integer value) { return value == null || value < 1 ? 1L : value.longValue(); }
    private long size(Integer value) { return value == null ? 10L : Math.max(1, Math.min(value, 100)); }
}
