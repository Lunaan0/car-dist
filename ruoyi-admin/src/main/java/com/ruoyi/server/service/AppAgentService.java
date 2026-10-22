package com.ruoyi.server.service;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.DistAgentActivation;
import com.ruoyi.server.entity.domain.DistAgentReminder;
import com.ruoyi.server.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistEquityGrant;
import com.ruoyi.server.entity.domain.DistEquityValuation;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistOpsWarningRecord;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.config.PromotionProperties;
import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarOrderLicense;
import com.ruoyi.server.entity.domain.DistAccessoryOrder;
import com.ruoyi.server.entity.domain.DistChargingOrder;
import com.ruoyi.server.entity.domain.DistChargingPile;
import com.ruoyi.server.entity.domain.DistChargingStation;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.dto.AgentReminderCreateDTO;
import com.ruoyi.server.entity.vo.AgentPerformanceExportVO;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.mapper.DistAgentReminderMapper;
import com.ruoyi.server.mapper.DistBusinessAttributionSnapshotMapper;
import com.ruoyi.server.mapper.DistEquityGrantMapper;
import com.ruoyi.server.mapper.DistEquityValuationMapper;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistOpsWarningRecordMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistReferralRecordMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.server.mapper.CarFinanceCaseMapper;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.DistAccessoryOrderMapper;
import com.ruoyi.server.mapper.DistChargingOrderMapper;
import com.ruoyi.server.mapper.DistChargingPileMapper;
import com.ruoyi.server.mapper.DistChargingStationMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderItemMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.server.mapper.DistStoreMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** 代理 APP 专用查询门面；所有经营数据先通过分公司树确定辖区边界。 */
@Service
@RequiredArgsConstructor
public class AppAgentService {
    private static final Logger log = LoggerFactory.getLogger(AppAgentService.class);

    private final AgentActivationService activationService;
    private final AgentCompanyScopeService scopeService;
    private final IDistContractSignRecordService contractService;
    private final DistOrderMapper orderMapper;
    private final DistBusinessAttributionSnapshotMapper attributionMapper;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistReferralRecordMapper referralMapper;
    private final IDistReferralIncomeDetailService referralIncomeService;
    private final OwnerReferralWithdrawalService referralWithdrawalService;
    private final DistEquityGrantMapper equityMapper;
    private final DistEquityValuationMapper valuationMapper;
    private final DistOpsWarningRecordMapper warningMapper;
    private final DistAgentReminderMapper reminderMapper;
    private final IBusinessOutboxService businessOutboxService;
    private final DistUserMapper userMapper;
    /** 代理推广功能按需使用，字段注入可保持历史服务测试构造器兼容。 */
    @Autowired
    private PromotionCodeService promotionCodeService;
    @Autowired
    private PromotionProperties promotionProperties;
    private final CarFinanceCaseMapper financeCaseMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final CarOrderLicenseMapper licenseMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistChargingOrderMapper chargingOrderMapper;
    private final DistChargingStationMapper chargingStationMapper;
    private final DistChargingPileMapper chargingPileMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistMaintenanceOrderItemMapper maintenanceOrderItemMapper;
    private final DistStoreMapper storeMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarVariantMapper variantMapper;
    private final CarModelMapper modelMapper;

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
        if (businessType != null && !businessType.isBlank()
            && !Set.of("all", "new_car", "finance", "insurance", "license", "accessory", "charging", "after_sale")
                .contains(businessType)) {
            throw new ServiceException("不支持的代理业务类型");
        }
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
            return attachStoreNames(result);
        }
        List<CarOrder> scopedOrders = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getId, CarOrder::getPaymentType).in(CarOrder::getStoreId, stores));
        List<Long> orderIds = scopedOrders.stream().map(CarOrder::getId).toList();
        if ("finance".equals(businessType)) {
            List<Long> loanOrderIds = scopedOrders.stream()
                .filter(order -> PaymentType.LOAN.equals(order.getPaymentType()))
                .map(CarOrder::getId).toList();
            if (loanOrderIds.isEmpty()) return result;
            Page<CarFinanceCase> source = financeCaseMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<CarFinanceCase>().in(CarFinanceCase::getOrderId, loanOrderIds)
                    .eq(status != null && !status.isBlank(), CarFinanceCase::getStatus, status)
                    .orderByDesc(CarFinanceCase::getUpdateTime));
            result.setTotal(source.getTotal()); result.setRecords(source.getRecords().stream().map(this::financeCard).toList()); return attachStoreNames(result);
        }
        if ("insurance".equals(businessType)) {
            if (orderIds.isEmpty()) return result;
            Page<CarInsurancePolicy> source = insurancePolicyMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<CarInsurancePolicy>().in(CarInsurancePolicy::getOrderId, orderIds)
                    .eq(status != null && !status.isBlank(), CarInsurancePolicy::getStatus, status)
                    .orderByDesc(CarInsurancePolicy::getUpdateTime));
            result.setTotal(source.getTotal()); result.setRecords(source.getRecords().stream().map(this::insuranceCard).toList()); return attachStoreNames(result);
        }
        if ("license".equals(businessType)) {
            if (orderIds.isEmpty()) return result;
            Page<CarOrderLicense> source = licenseMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<CarOrderLicense>().in(CarOrderLicense::getOrderId, orderIds)
                    .eq(status != null && !status.isBlank(), CarOrderLicense::getLicenseStatus, status)
                    .orderByDesc(CarOrderLicense::getUpdateTime));
            result.setTotal(source.getTotal()); result.setRecords(source.getRecords().stream().map(this::licenseCard).toList()); return attachStoreNames(result);
        }
        if ("accessory".equals(businessType)) {
            Page<DistAccessoryOrder> source = accessoryOrderMapper.selectPage(new Page<>(result.getCurrent(), result.getSize()),
                new LambdaQueryWrapper<DistAccessoryOrder>().in(DistAccessoryOrder::getStoreId, stores)
                    .eq(status != null && !status.isBlank(), DistAccessoryOrder::getOrderStatus, status)
                    .orderByDesc(DistAccessoryOrder::getUpdateTime));
            result.setTotal(source.getTotal());
            result.setRecords(source.getRecords().stream().map(this::accessoryCard).toList());
            attachSnapshotMetadata(result.getRecords(), "accessory", "accessory_order_commission");
            return attachStoreNames(result);
        }
        Page<DistBusinessAttributionSnapshot> source = attributionMapper.selectPage(
            new Page<>(result.getCurrent(), result.getSize()),
            new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
                .eq(DistBusinessAttributionSnapshot::getBusinessType, businessType)
                .eq(DistBusinessAttributionSnapshot::getSourceType, sourceTypeFor(businessType))
                .in(DistBusinessAttributionSnapshot::getStoreId, stores)
                .orderByDesc(DistBusinessAttributionSnapshot::getCreateTime));
        ServiceCardsResult serviceCards = serviceBusinessCards(source.getRecords());
        result.setTotal(Math.max(0L, source.getTotal() - serviceCards.skippedCount()));
        result.setRecords(serviceCards.cards());
        return attachStoreNames(result);
    }

    /** 聚合页只返回代理可见的七类业务卡片；详情仍按 businessType 回到各自业务表校验。 */
    private Page<Map<String, Object>> allBusinessOrders(List<Long> stores, Page<Map<String, Object>> page) {
        List<Map<String, Object>> cards = new ArrayList<>();
        List<CarOrder> orders = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>().in(CarOrder::getStoreId, stores));
        List<Long> orderIds = orders.stream().map(CarOrder::getId).toList();
        List<Long> loanOrderIds = orders.stream()
            .filter(order -> PaymentType.LOAN.equals(order.getPaymentType()))
            .map(CarOrder::getId).toList();
        cards.addAll(orders.stream().map(this::orderCard).toList());
        if (!orderIds.isEmpty()) {
            if (!loanOrderIds.isEmpty()) {
                cards.addAll(financeCaseMapper.selectList(new LambdaQueryWrapper<CarFinanceCase>()
                    .in(CarFinanceCase::getOrderId, loanOrderIds)).stream().map(this::financeCard).toList());
            }
            cards.addAll(insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>().in(CarInsurancePolicy::getOrderId, orderIds)).stream().map(this::insuranceCard).toList());
            cards.addAll(licenseMapper.selectList(new LambdaQueryWrapper<CarOrderLicense>().in(CarOrderLicense::getOrderId, orderIds)).stream().map(this::licenseCard).toList());
        }
        List<Map<String, Object>> accessoryCards = accessoryOrderMapper.selectList(
            new LambdaQueryWrapper<DistAccessoryOrder>().in(DistAccessoryOrder::getStoreId, stores))
            .stream().map(this::accessoryCard).toList();
        attachSnapshotMetadata(accessoryCards, "accessory", "accessory_order_commission");
        cards.addAll(accessoryCards);
        List<DistBusinessAttributionSnapshot> serviceSnapshots = attributionMapper.selectList(new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
            .in(DistBusinessAttributionSnapshot::getStoreId, stores)
            .in(DistBusinessAttributionSnapshot::getBusinessType, List.of("charging", "after_sale")));
        cards.addAll(serviceBusinessCards(serviceSnapshots.stream()
            .filter(snapshot -> sourceTypeFor(snapshot.getBusinessType()).equals(snapshot.getSourceType()))
            .toList()).cards());
        cards.sort((left, right) -> Long.compare(cardCreatedAt(right), cardCreatedAt(left)));
        long from = (page.getCurrent() - 1) * page.getSize();
        page.setTotal(cards.size());
        page.setRecords(from >= cards.size() ? List.of() : cards.subList((int) from, (int) Math.min(from + page.getSize(), cards.size())));
        return attachStoreNames(page);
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
            return sanitizeBusinessCard(result);
        }
        if ("finance".equals(businessType)) {
            CarFinanceCase item = financeCaseMapper.selectById(id);
            CarOrder order = item == null ? null : orderMapper.selectById(item.getOrderId());
            assertScopedOrder(scope, order);
            Map<String, Object> result = financeCard(item);
            result.put("timeline", timeline(item.getSubmittedTime(), "已提交金融申请", item.getApprovedTime(), "金融审核完成", item.getFundedTime(), "已放款"));
            result.put("materialCompleteness", item.getSubmittedTime() == null ? "incomplete" : "submitted");
            result.put("rejectionReason", Objects.toString(item.getRejectionReason(), ""));
            result.put("sensitiveMaterialVisible", false); return sanitizeBusinessCard(result);
        }
        if ("insurance".equals(businessType)) {
            CarInsurancePolicy item = insurancePolicyMapper.selectById(id);
            CarOrder order = item == null ? null : orderMapper.selectById(item.getOrderId()); assertScopedOrder(scope, order);
            Map<String, Object> result = insuranceCard(item);
            result.put("timeline", timeline(item.getPaidTime(), "保费已支付", item.getEffectiveDate() == null ? null : item.getEffectiveDate().atStartOfDay(), "保单已生效", null, ""));
            return sanitizeBusinessCard(result);
        }
        if ("license".equals(businessType)) {
            CarOrderLicense item = licenseMapper.selectById(id);
            CarOrder order = item == null ? null : orderMapper.selectById(item.getOrderId()); assertScopedOrder(scope, order);
            Map<String, Object> result = licenseCard(item);
            result.put("timeline", timeline(item.getOwnerSelectionSubmittedTime(), "车主选号已提交", item.getArchiveTime(), "牌证资料已归档", item.getCompletedTime(), "上牌已完成"));
            result.put("materialStatus", item.getMaterialStatus()); result.put("rejectionReason", Objects.toString(item.getMaterialRemark(), "")); return sanitizeBusinessCard(result);
        }
        if ("accessory".equals(businessType)) {
            DistAccessoryOrder item = accessoryOrderMapper.selectById(id);
            if (item == null || item.getStoreId() == null || !scope.getStoreIds().contains(item.getStoreId())) throw new com.ruoyi.common.exception.ServiceException("该业务不在当前代理辖区内");
            Map<String, Object> result = accessoryCard(item);
            result.put("sourceType", "accessory_order_commission");
            result.put("totalAmountCents", toCents(item.getTotalAmount()));
            result.put("discountAmountCents", toCents(item.getDiscountAmount()));
            result.put("payAmountCents", toCents(item.getPayAmount()));
            result.put("installationMethod", item.getInstallationMethod());
            result.put("deliveryMethod", item.getDeliveryMethod());
            result.put("paidAt", item.getPaidAt());
            result.put("shippedAt", item.getShippedAt());
            result.put("installedAt", item.getInstalledAt());
            result.put("completedAt", item.getCompletedAt());
            result.put("timeline", timeline(item.getPaidAt(), "配件已支付", item.getShippedAt(), "配件已发货", item.getCompletedAt(), "配件订单已完成"));
            attachSnapshotMetadata(List.of(result), "accessory", "accessory_order_commission");
            attachStoreNames(List.of(result));
            return result;
        }
        if ("charging".equals(businessType)) {
            DistBusinessAttributionSnapshot snapshot = resolveServiceSnapshot(
                "charging", "charging_order_commission", id);
            assertScopedSnapshot(scope, snapshot);
            DistChargingOrder order = chargingOrderMapper.selectById(snapshot.getSourceId());
            if (order == null) {
                throw new ServiceException("充电订单不存在或已删除");
            }
            Map<String, Object> result = chargingCard(snapshot, order);
            result.put("startTime", order.getStartTime());
            result.put("endTime", order.getEndTime());
            result.put("durationMin", order.getDurationMin());
            result.put("electricityKwh", order.getElectricityKwh());
            result.put("serviceFeeCents", toCents(order.getServiceFee()));
            result.put("electricityFeeCents", toCents(order.getElectricityFee()));
            result.put("parkingFeeCents", toCents(order.getParkingFee()));
            result.put("payStatus", order.getPayStatus());
            result.put("payWay", order.getPayWay());
            result.put("payTime", order.getPayTime());
            enrichChargingEquipment(result, order);
            attachStoreNames(List.of(result));
            return result;
        }
        if ("after_sale".equals(businessType)) {
            DistBusinessAttributionSnapshot snapshot = resolveServiceSnapshot(
                "after_sale", "maintenance_order_commission", id);
            assertScopedSnapshot(scope, snapshot);
            DistMaintenanceOrder order = maintenanceOrderMapper.selectById(snapshot.getSourceId());
            if (order == null) {
                throw new ServiceException("售后订单不存在或已删除");
            }
            Map<String, Object> result = maintenanceCard(snapshot, order);
            result.put("appointmentDate", order.getAppointmentDate());
            result.put("appointmentTime", order.getAppointmentTime());
            result.put("estimatedDuration", order.getEstimatedDuration());
            result.put("serviceFeeCents", toCents(order.getServiceFee()));
            result.put("payStatus", order.getPayStatus());
            result.put("finishTime", order.getFinishTime());
            result.put("completionRemark", order.getCompletionRemark());
            result.put("items", maintenanceItems(order.getId()));
            attachStoreNames(List.of(result));
            return result;
        }
        throw new ServiceException("不支持的代理业务类型");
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

    /**
     * 返回当前公司与整个辖区的公司目录。目录数据与负责人账号解耦，未配置负责人时公司仍会展示。
     */
    public Map<String, Object> companyTeam(Long userId, String keyword) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, true);
        List<DistCompany> scopedCompanies = scope.getCompanies();
        Map<Long, DistCompany> companyIndex = scopedCompanies.stream()
            .collect(Collectors.toMap(DistCompany::getId, Function.identity(), (left, right) -> left,
                LinkedHashMap::new));

        Map<Long, List<DistCompany>> children = new LinkedHashMap<>();
        for (DistCompany company : scopedCompanies) {
            children.computeIfAbsent(company.getParentId(), ignored -> new ArrayList<>()).add(company);
        }

        Map<Long, DistUser> representatives = new LinkedHashMap<>();
        for (DistUser user : scopeService.listCompanyRepresentatives(scope)) {
            DistCompany company = companyIndex.get(user.getCompanyId());
            if (company != null && isCompanyRepresentative(company, user)) {
                representatives.putIfAbsent(company.getId(), user);
            }
        }

        // 从门店向上汇总各公司分支覆盖的门店，只构建一次组织树，避免逐公司重复查询。
        Map<Long, Set<Long>> branchStores = new LinkedHashMap<>();
        for (int index = scopedCompanies.size() - 1; index >= 0; index--) {
            DistCompany company = scopedCompanies.get(index);
            Set<Long> storeIds = new LinkedHashSet<>();
            if (company.getStoreId() != null) storeIds.add(company.getStoreId());
            for (DistCompany child : children.getOrDefault(company.getId(), List.of())) {
                storeIds.addAll(branchStores.getOrDefault(child.getId(), Set.of()));
            }
            branchStores.put(company.getId(), storeIds);
        }

        Map<Long, Long> orderCountByStore = scope.getStoreIds().isEmpty() ? Map.of()
            : orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                .select(CarOrder::getStoreId)
                .in(CarOrder::getStoreId, scope.getStoreIds()))
                .stream().filter(order -> order.getStoreId() != null)
                .collect(Collectors.groupingBy(CarOrder::getStoreId, LinkedHashMap::new, Collectors.counting()));

        DistCompany current = scope.getCompany();
        List<Map<String, Object>> allCompanies = scopedCompanies.stream()
            .filter(company -> !Objects.equals(company.getId(), current.getId()))
            .sorted(Comparator.comparingInt((DistCompany company) -> companyTypeOrder(company.getCompanyType()))
                .thenComparing(DistCompany::getCompanyName, Comparator.nullsLast(String::compareTo))
                .thenComparing(DistCompany::getId, Comparator.nullsLast(Long::compareTo)))
            .map(company -> companyCard(company, companyIndex.get(company.getParentId()),
                representatives.get(company.getId()), branchStores.getOrDefault(company.getId(), Set.of()),
                orderCountByStore, current.getId()))
            .toList();
        List<Map<String, Object>> matchedCompanies = allCompanies.stream()
            .filter(company -> companyMatches(company, keyword))
            .toList();

        Map<String, Object> currentCompany = new LinkedHashMap<>();
        currentCompany.put("companyId", current.getId());
        currentCompany.put("companyName", current.getCompanyName());
        currentCompany.put("companyType", current.getCompanyType());
        currentCompany.put("companyTypeName", companyTypeName(current.getCompanyType()));
        currentCompany.put("regionText", regionText(current));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("currentCompany", currentCompany);
        result.put("companies", matchedCompanies);
        result.put("total", allCompanies.size());
        result.put("matchedCount", matchedCompanies.size());
        return result;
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
        String content = dto.getReminderContent().trim();
        DistAgentReminder reminder = new DistAgentReminder();
        reminder.setSenderUserId(userId);
        reminder.setTargetUserId(targetUserId);
        reminder.setTargetCompanyId(target.getCompanyId());
        reminder.setReminderType(dto.getReminderType());
        reminder.setReminderContent(content);
        reminder.setReminderStatus("sent");
        reminder.setCreateBy("agent:" + userId);
        reminderMapper.insert(reminder);

        DistUser sender = userMapper.selectById(userId);
        String senderName = sender == null ? null : sender.getRealName();
        if (senderName == null || senderName.isBlank()) {
            senderName = "上级代理";
        } else {
            senderName = senderName.trim();
        }
        // 督办记录与站内消息事件在同一事务写入，通知失败时由 Outbox 后台重试。
        businessOutboxService.appendPersonalScenePublish(
            "agent_reminder",
            reminder.getId(),
            "agent_operation_reminder",
            targetUserId,
            "agent-operation-reminder-" + reminder.getId(),
            senderName + "发起了运营督办",
            content,
            null,
            null);
        return reminder.getId();
    }

    public Map<String, Object> incomeSummary(Long userId) {
        activationService.requireEffective(userId);
        // 代理直推页复用个人推广钱包的账本汇总，避免 source income 看不到 settling，
        // 或把 available 错当作可提现的两套口径。
        var personalWallet = referralWithdrawalService.wallet(userId);
        long frozen = value(personalWallet.getFrozenAmountCents());
        long pendingSettlement = value(personalWallet.getPendingFinanceAmountCents());
        long settling = value(personalWallet.getSettlingAmountCents());
        long available = value(personalWallet.getWithdrawableAmountCents());
        long withdrawing = value(personalWallet.getWithdrawingAmountCents());
        long withdrawn = personalWallet.getWithdrawnAmountCents() == null ? 0L : personalWallet.getWithdrawnAmountCents();

        List<DistFinanceLedger> regionalRows = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
            .eq(DistFinanceLedger::getLedgerType, "monthly_dividend"));
        long regionalPending = sumLedger(regionalRows, "pending");
        long regionalAvailable = sumLedger(regionalRows, "available");
        long regionalSettled = sumLedger(regionalRows, "settled");
        long regionalWithdrawing = sumLedger(regionalRows, "withdrawing");
        long regionalWithdrawn = sumLedger(regionalRows, "withdrawn");

        Map<String, Object> personal = new LinkedHashMap<>();
        personal.put("frozenCents", frozen);
        personal.put("pendingSettlementCents", pendingSettlement);
        personal.put("settlingCents", settling);
        personal.put("withdrawableCents", available);
        personal.put("availableCents", available);
        personal.put("withdrawingCents", withdrawing);
        personal.put("withdrawnCents", withdrawn);
        personal.put("totalCents", value(personalWallet.getTotalAmountCents()));
        Map<String, Object> regional = new LinkedHashMap<>();
        regional.put("pendingCents", regionalPending);
        regional.put("availableCents", regionalAvailable);
        regional.put("settledCents", regionalSettled);
        regional.put("withdrawingCents", regionalWithdrawing);
        regional.put("withdrawnCents", regionalWithdrawn);
        regional.put("totalCents", regionalPending + regionalAvailable + regionalSettled
            + regionalWithdrawing + regionalWithdrawn);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("personalPromotion", personal);
        result.put("regionalDividend", regional);
        return result;
    }

    private long sumReferralIncome(List<DistReferralIncomeDetail> rows, String status) {
        return rows.stream().filter(item -> status.equals(item.getIncomeStatus()))
            .map(DistReferralIncomeDetail::getAmountCents).filter(Objects::nonNull)
            .mapToLong(Long::longValue).sum();
    }

    private long value(Long amount) {
        return amount == null ? 0L : amount;
    }

    private long sumLedger(List<DistFinanceLedger> rows, String status) {
        return rows.stream().filter(item -> status.equals(item.getLedgerStatus()))
            .map(DistFinanceLedger::getAmountCents).filter(Objects::nonNull)
            .mapToLong(Long::longValue).sum();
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

    /**
     * 兼容仍按自然日期范围查询的旧调用方；新页面应传 period，由后端统一计算周期边界。
     */
    public Map<String, Object> performance(Long userId, LocalDate start, LocalDate end) {
        return performance(userId, null, start, end);
    }

    /**
     * 查询代理员个人业绩。
     *
     * <p>订单数按下单时间统计，成交数与成交金额按交付时间统计，收益按台账发生时间统计。
     * 四类指标都使用同一个左闭右开时间区间，避免跨天边界出现重复或遗漏。</p>
     */
    public Map<String, Object> performance(Long userId, String period, LocalDate start, LocalDate end) {
        PerformanceRange range = resolvePerformanceRange(period, start, end, LocalDate.now());
        AgentCompanyScopeService.Scope scope = scopeService.resolve(userId, true);
        LocalDateTime from = range.start().atStartOfDay();
        LocalDateTime to = range.end().plusDays(1).atStartOfDay();

        // 空辖区必须返回空数据，不能省略 in 条件后退化为查询全平台订单。
        List<CarOrder> candidateOrders = scope.getStoreIds().isEmpty() ? List.of()
            : orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                .in(CarOrder::getStoreId, scope.getStoreIds())
                .and(wrapper -> wrapper.ge(CarOrder::getCreateTime, from).lt(CarOrder::getCreateTime, to)
                    .or().ge(CarOrder::getDeliveredTime, from).lt(CarOrder::getDeliveredTime, to)));
        List<CarOrder> createdOrders = candidateOrders.stream()
            .filter(item -> isInRange(toLocalDateTime(item.getCreateTime()), from, to)).toList();
        List<CarOrder> completedOrders = candidateOrders.stream()
            .filter(item -> isInRange(item.getDeliveredTime(), from, to)).toList();
        long gmv = completedOrders.stream().map(CarOrder::getTotalAmount).filter(Objects::nonNull)
            .mapToLong(Long::longValue).sum();
        long referred = referralMapper.selectCount(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, userId).ge(DistReferralRecord::getCreateTime, from)
            .lt(DistReferralRecord::getCreateTime, to));
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
            .in(DistFinanceLedger::getLedgerStatus, List.of("settled", "available"))
            .ge(DistFinanceLedger::getOccurredTime, from).lt(DistFinanceLedger::getOccurredTime, to));
        long settledIncome = ledgers.stream().map(DistFinanceLedger::getAmountCents).filter(Objects::nonNull)
            .mapToLong(Long::longValue).sum();

        List<Map<String, Object>> trend = buildPerformanceTrend(createdOrders, range);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", range.period().code);
        result.put("startDate", range.start());
        result.put("endDate", range.end());
        result.put("trendGranularity", range.granularity().code);
        result.put("orderCount", createdOrders.size());
        result.put("completedOrderCount", completedOrders.size());
        result.put("gmvCents", gmv);
        result.put("settledIncomeCents", settledIncome);
        result.put("referralCount", referred);
        result.put("orderConversionRate", referred == 0 ? BigDecimal.ZERO
            : BigDecimal.valueOf(createdOrders.size() * 100.0 / referred)
                .setScale(2, java.math.RoundingMode.HALF_UP));
        result.put("completedConversionRate", referred == 0 ? BigDecimal.ZERO
            : BigDecimal.valueOf(completedOrders.size() * 100.0 / referred)
                .setScale(2, java.math.RoundingMode.HALF_UP));
        result.put("trend", trend);
        return result;
    }

    /** 页面与导出共用 performance，确保用户下载到的就是当前选中周期的数据。 */
    public List<AgentPerformanceExportVO> performanceExportRows(Long userId, String period,
                                                                 LocalDate start, LocalDate end) {
        Map<String, Object> report = performance(userId, period, start, end);
        String periodStart = Objects.toString(report.get("startDate"), "");
        String periodEnd = Objects.toString(report.get("endDate"), "");
        List<AgentPerformanceExportVO> rows = new ArrayList<>();
        rows.add(exportSummaryRow("辖区订单", report.get("orderCount"), "单", periodStart, periodEnd));
        rows.add(exportSummaryRow("辖区成交", report.get("completedOrderCount"), "单", periodStart, periodEnd));
        rows.add(exportSummaryRow("转介绍", report.get("referralCount"), "人", periodStart, periodEnd));
        rows.add(exportSummaryRow("成交金额", report.get("gmvCents"), "分", periodStart, periodEnd));
        rows.add(exportSummaryRow("我的收益", report.get("settledIncomeCents"), "分", periodStart, periodEnd));
        rows.add(exportSummaryRow("订单转化率", report.get("orderConversionRate"), "%", periodStart, periodEnd));
        rows.add(exportSummaryRow("成交转化率", report.get("completedConversionRate"), "%", periodStart, periodEnd));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> trend = (List<Map<String, Object>>) report.get("trend");
        for (Map<String, Object> point : trend) {
            rows.add(new AgentPerformanceExportVO("趋势明细", "订单数", periodStart, periodEnd,
                Objects.toString(point.get("bucketStart"), ""),
                Objects.toString(point.get("bucketEndExclusive"), ""),
                Objects.toString(point.get("orderCount"), "0"), "单"));
        }
        return rows;
    }

    private AgentPerformanceExportVO exportSummaryRow(String metric, Object value, String unit,
                                                        String periodStart, String periodEnd) {
        return new AgentPerformanceExportVO("汇总", metric, periodStart, periodEnd,
            "", "", Objects.toString(value, "0"), unit);
    }

    private List<Map<String, Object>> buildPerformanceTrend(List<CarOrder> orders, PerformanceRange range) {
        List<Map<String, Object>> trend = new ArrayList<>();
        LocalDateTime cursor = range.start().atStartOfDay();
        LocalDateTime reportEndExclusive = range.end().plusDays(1).atStartOfDay();
        while (cursor.isBefore(reportEndExclusive)) {
            LocalDateTime bucketEnd = nextBucket(cursor, range.granularity());
            if (bucketEnd.isAfter(reportEndExclusive)) {
                bucketEnd = reportEndExclusive;
            }
            LocalDateTime bucketStart = cursor;
            LocalDateTime finalBucketEnd = bucketEnd;
            long count = orders.stream().map(item -> toLocalDateTime(item.getCreateTime()))
                .filter(value -> isInRange(value, bucketStart, finalBucketEnd)).count();
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("bucketStart", bucketStart);
            point.put("bucketEndExclusive", finalBucketEnd);
            point.put("orderCount", count);
            trend.add(point);
            cursor = bucketEnd;
        }
        return trend;
    }

    private LocalDateTime nextBucket(LocalDateTime cursor, TrendGranularity granularity) {
        return switch (granularity) {
            case FOUR_HOURS -> cursor.plusHours(4);
            case WEEK -> cursor.plusDays(7);
            case MONTH -> cursor.toLocalDate().withDayOfMonth(1).plusMonths(1).atStartOfDay();
            case DAY -> cursor.plusDays(1);
        };
    }

    private PerformanceRange resolvePerformanceRange(String value, LocalDate start, LocalDate end,
                                                      LocalDate today) {
        if (value == null || value.isBlank()) {
            if (start != null || end != null) {
                LocalDate resolvedStart = start == null ? today.withDayOfMonth(1) : start;
                LocalDate resolvedEnd = end == null ? today : end;
                validatePerformanceRange(resolvedStart, resolvedEnd);
                long days = ChronoUnit.DAYS.between(resolvedStart, resolvedEnd) + 1;
                TrendGranularity granularity = days <= 31 ? TrendGranularity.DAY
                    : days <= 92 ? TrendGranularity.WEEK : TrendGranularity.MONTH;
                return new PerformanceRange(PerformancePeriod.CUSTOM, resolvedStart, resolvedEnd, granularity);
            }
            value = PerformancePeriod.MONTH.code;
        }
        PerformancePeriod period = PerformancePeriod.from(value);
        LocalDate resolvedStart = switch (period) {
            case DAY -> today;
            case MONTH -> today.withDayOfMonth(1);
            case QUARTER -> today.withMonth(((today.getMonthValue() - 1) / 3) * 3 + 1).withDayOfMonth(1);
            case YEAR -> today.withDayOfYear(1);
            case CUSTOM -> throw new ServiceException("自定义周期必须提供开始或结束日期");
        };
        TrendGranularity granularity = switch (period) {
            case DAY -> TrendGranularity.FOUR_HOURS;
            case MONTH -> TrendGranularity.WEEK;
            case QUARTER, YEAR -> TrendGranularity.MONTH;
            case CUSTOM -> TrendGranularity.DAY;
        };
        return new PerformanceRange(period, resolvedStart, today, granularity);
    }

    private void validatePerformanceRange(LocalDate start, LocalDate end) {
        if (start.isAfter(end)) {
            throw new ServiceException("统计开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(start, end) > 366) {
            throw new ServiceException("业绩统计区间不能超过一年");
        }
    }

    private boolean isInRange(LocalDateTime value, LocalDateTime from, LocalDateTime to) {
        return value != null && !value.isBefore(from) && value.isBefore(to);
    }

    private LocalDateTime toLocalDateTime(java.util.Date value) {
        return value == null ? null : value.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
    }

    private enum PerformancePeriod {
        DAY("day"), MONTH("month"), QUARTER("quarter"), YEAR("year"), CUSTOM("custom");

        private final String code;

        PerformancePeriod(String code) {
            this.code = code;
        }

        private static PerformancePeriod from(String value) {
            for (PerformancePeriod period : values()) {
                if (period.code.equalsIgnoreCase(value)) {
                    return period;
                }
            }
            throw new ServiceException("period 仅支持 day、month、quarter、year");
        }
    }

    private enum TrendGranularity {
        FOUR_HOURS("four_hours"), DAY("day"), WEEK("week"), MONTH("month");

        private final String code;

        TrendGranularity(String code) {
            this.code = code;
        }
    }

    private record PerformanceRange(PerformancePeriod period, LocalDate start, LocalDate end,
                                    TrendGranularity granularity) {
    }

    public Map<String, Object> promotion(Long userId) {
        activationService.requireEffective(userId);
        String code = promotionCodeService.assignAgentCodeIfMissing(userId);
        String link = promotionProperties.normalizedH5BaseUrl() + "/h5/promote?promotionCode="
            + URLEncoder.encode(code, StandardCharsets.UTF_8);
        return Map.of("promotionCode", code, "promotionLink", link, "qrPayload", link,
            "orderingMode", "owner_self_service");
    }

    public Page<DistReferralRecord> promotionRecords(Long userId, Integer current, Integer size) {
        activationService.requireEffective(userId);
        return referralMapper.selectPage(new Page<>(page(current), size(size)),
            new LambdaQueryWrapper<DistReferralRecord>().eq(DistReferralRecord::getReferrerId, userId)
                .orderByDesc(DistReferralRecord::getCreateTime));
    }

    /** 区域代理推广统计使用累计口径，成交只认该代理推荐关系中的客户，不混入辖区其他门店订单。 */
    public Map<String, Object> promotionStatistics(Long userId) {
        activationService.requireEffective(userId);
        List<DistReferralRecord> referralRecords = referralMapper.selectList(
            new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getReferrerId, userId)
                .and(query -> query.eq(DistReferralRecord::getReferralType, "car")
                    .or().isNull(DistReferralRecord::getReferralType))
                .and(query -> query.ne(DistReferralRecord::getStatus, "cancelled")
                    .or().isNull(DistReferralRecord::getStatus)));
        Set<Long> customerIds = referralRecords.stream()
            .flatMap(record -> java.util.stream.Stream.of(record.getBindUserId(), record.getRefereeUserId()))
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        Set<Long> completedCustomerIds = customerIds.isEmpty() ? Set.of()
            : orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                .select(CarOrder::getCustomerUserId)
                .eq(CarOrder::getReferrerUserId, userId)
                .in(CarOrder::getCustomerUserId, customerIds)
                .ne(CarOrder::getOrderStatus, com.ruoyi.server.enums.CarOrderStatus.CANCELED)
                .and(query -> query.isNotNull(CarOrder::getOrderPaidTime)
                    .or().isNotNull(CarOrder::getDeliveredTime)))
                .stream().map(CarOrder::getCustomerUserId).filter(Objects::nonNull)
                .collect(Collectors.toSet());

        int boundCount = customerIds.size();
        int completedCount = completedCustomerIds.size();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("boundCustomerCount", boundCount);
        result.put("referralRecordCount", referralRecords.size());
        result.put("pendingCustomerCount", Math.max(0, boundCount - completedCount));
        result.put("completedCustomerCount", completedCount);
        return result;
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
        enrichOrderCustomerAndVehicle(result, item);
        return result;
    }

    private Map<String, Object> businessCard(DistBusinessAttributionSnapshot item) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", item.getSourceId());
        result.put("snapshotId", item.getId());
        result.put("businessType", item.getBusinessType());
        result.put("businessNo", item.getSourceNo());
        result.put("sourceId", item.getSourceId());
        result.put("sourceType", item.getSourceType());
        result.put("storeId", item.getStoreId());
        result.put("status", "processing");
        result.put("createdAt", item.getCreateTime());
        if (item.getBuyerUserId() != null) {
            result.put("customerName", customerName(item.getBuyerUserId()));
        }
        return result;
    }

    /**
     * 充电、售后列表的分页依据是冻结归属快照，但页面必须展示真实业务主单。
     * 这里按业务类型批量读取主单，既保留快照确定的辖区门店，也避免逐卡查询造成 N+1。
     */
    private ServiceCardsResult serviceBusinessCards(List<DistBusinessAttributionSnapshot> snapshots) {
        if (snapshots == null || snapshots.isEmpty()) {
            return new ServiceCardsResult(List.of(), 0);
        }
        List<Long> chargingIds = sourceIds(snapshots, "charging");
        List<Long> maintenanceIds = sourceIds(snapshots, "after_sale");
        Map<Long, DistChargingOrder> chargingById = chargingIds.isEmpty() ? Map.of()
            : chargingOrderMapper.selectBatchIds(chargingIds).stream()
                .collect(Collectors.toMap(DistChargingOrder::getId, Function.identity()));
        Map<Long, DistMaintenanceOrder> maintenanceById = maintenanceIds.isEmpty() ? Map.of()
            : maintenanceOrderMapper.selectBatchIds(maintenanceIds).stream()
                .collect(Collectors.toMap(DistMaintenanceOrder::getId, Function.identity()));

        List<Map<String, Object>> cards = new ArrayList<>();
        int skippedCount = 0;
        for (DistBusinessAttributionSnapshot snapshot : snapshots) {
            if ("charging".equals(snapshot.getBusinessType())) {
                DistChargingOrder order = chargingById.get(snapshot.getSourceId());
                if (order == null) {
                    skippedCount++;
                    log.warn("代理业务列表跳过失效充电归属快照: snapshotId={}, sourceId={}",
                        snapshot.getId(), snapshot.getSourceId());
                    continue;
                }
                cards.add(chargingCard(snapshot, order));
                continue;
            }
            if ("after_sale".equals(snapshot.getBusinessType())) {
                DistMaintenanceOrder order = maintenanceById.get(snapshot.getSourceId());
                if (order == null) {
                    skippedCount++;
                    log.warn("代理业务列表跳过失效售后归属快照: snapshotId={}, sourceId={}",
                        snapshot.getId(), snapshot.getSourceId());
                    continue;
                }
                cards.add(maintenanceCard(snapshot, order));
                continue;
            }
            throw new ServiceException("不支持的代理业务来源");
        }
        return new ServiceCardsResult(cards, skippedCount);
    }

    private record ServiceCardsResult(List<Map<String, Object>> cards, int skippedCount) {
    }

    private String sourceTypeFor(String businessType) {
        return switch (businessType) {
            case "charging" -> "charging_order_commission";
            case "after_sale" -> "maintenance_order_commission";
            default -> throw new ServiceException("不支持的代理业务类型");
        };
    }

    private List<Long> sourceIds(List<DistBusinessAttributionSnapshot> snapshots, String businessType) {
        return snapshots.stream()
            .filter(item -> businessType.equals(item.getBusinessType()) && item.getSourceId() != null)
            .map(DistBusinessAttributionSnapshot::getSourceId)
            .distinct()
            .toList();
    }

    private Map<String, Object> chargingCard(DistBusinessAttributionSnapshot snapshot, DistChargingOrder order) {
        Map<String, Object> result = businessCard(snapshot);
        result.put("businessNo", order.getOrderNo());
        result.put("status", order.getOrderStatus());
        result.put("orderStatus", order.getOrderStatus());
        result.put("payStatus", order.getPayStatus());
        result.put("amountCents", toCents(order.getTotalAmount()));
        result.put("createdAt", order.getCreateTime());
        result.put("updatedAt", order.getUpdateTime());
        result.put("customerName", customerName(order.getUserId()));
        return result;
    }

    private Map<String, Object> maintenanceCard(DistBusinessAttributionSnapshot snapshot, DistMaintenanceOrder order) {
        Map<String, Object> result = businessCard(snapshot);
        result.put("businessNo", order.getOrderNo());
        result.put("status", order.getOrderStatus());
        result.put("orderStatus", order.getOrderStatus());
        result.put("payStatus", order.getPayStatus());
        result.put("amountCents", toCents(order.getTotalAmount()));
        result.put("createdAt", order.getCreateTime());
        result.put("updatedAt", order.getUpdateTime());
        result.put("customerName", Objects.toString(order.getContactName(), customerName(order.getUserId())));
        return result;
    }

    private Map<String, Object> financeCard(CarFinanceCase item) {
        Long amount = item.getApprovedAmountCents();
        if (amount == null || amount <= 0L) {
            amount = item.getApplicationAmountCents();
        }
        if (amount != null && amount <= 0L) {
            amount = null;
        }
        Map<String, Object> result = baseBusinessCard(item.getId(), "finance", "FIN-" + item.getId(), item.getStatus(), amount, item.getCreateTime(), item.getUpdateTime());
        result.put("orderId", item.getOrderId());
        result.put("institutionName", Objects.toString(item.getInstitutionName(), ""));
        enrichOrderCustomerAndVehicle(result, item.getOrderId());
        return result;
    }

    private Map<String, Object> insuranceCard(CarInsurancePolicy item) {
        Map<String, Object> result = baseBusinessCard(item.getId(), "insurance", item.getPolicyNo(), item.getStatus(), item.getPremiumCents(), item.getCreateTime(), item.getUpdateTime());
        result.put("orderId", item.getOrderId());
        result.put("payStatus", item.getPayStatus());
        result.put("insurerName", Objects.toString(item.getInsurerName(), ""));
        enrichOrderCustomerAndVehicle(result, item.getOrderId());
        return result;
    }

    private Map<String, Object> licenseCard(CarOrderLicense item) {
        Map<String, Object> result = baseBusinessCard(item.getId(), "license", Objects.toString(item.getAcceptanceNo(), "LICENSE-" + item.getId()), item.getLicenseStatus(), null, item.getCreateTime(), item.getUpdateTime());
        result.put("orderId", item.getOrderId());
        result.put("materialStatus", item.getMaterialStatus());
        result.put("vin", Objects.toString(item.getVin(), ""));
        result.put("plateNo", Objects.toString(item.getPlateNo(), ""));
        enrichOrderCustomerAndVehicle(result, item.getOrderId());
        return result;
    }

    private Map<String, Object> accessoryCard(DistAccessoryOrder item) {
        Long cents = item.getPayAmount() == null ? null : item.getPayAmount().movePointRight(2).longValue();
        String status = item.getOrderStatus() == null ? null : String.valueOf(item.getOrderStatus());
        Map<String, Object> result = baseBusinessCard(item.getId(), "accessory", item.getOrderNo(), status, cents, item.getCreateTime(), item.getUpdateTime());
        result.put("sourceType", "accessory_order_commission");
        result.put("orderStatus", item.getOrderStatus());
        result.put("storeId", item.getStoreId());
        result.put("customerName", Objects.toString(item.getReceiverName(), ""));
        return result;
    }

    private void attachSnapshotMetadata(List<Map<String, Object>> cards, String businessType, String sourceType) {
        if (cards == null || cards.isEmpty()) {
            return;
        }
        List<Long> sourceIds = cards.stream().map(card -> card.get("id"))
            .filter(Long.class::isInstance).map(Long.class::cast).distinct().toList();
        if (sourceIds.isEmpty()) {
            return;
        }
        Map<Long, DistBusinessAttributionSnapshot> snapshots = attributionMapper.selectList(
            new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
                .eq(DistBusinessAttributionSnapshot::getBusinessType, businessType)
                .eq(DistBusinessAttributionSnapshot::getSourceType, sourceType)
                .in(DistBusinessAttributionSnapshot::getSourceId, sourceIds))
            .stream().collect(Collectors.toMap(DistBusinessAttributionSnapshot::getSourceId,
                Function.identity(), (left, right) -> left));
        cards.forEach(card -> {
            DistBusinessAttributionSnapshot snapshot = snapshots.get(card.get("id"));
            if (snapshot != null) {
                card.put("snapshotId", snapshot.getId());
            }
        });
    }

    private Page<Map<String, Object>> attachStoreNames(Page<Map<String, Object>> page) {
        attachStoreNames(page.getRecords());
        return page;
    }

    private void attachStoreNames(List<Map<String, Object>> cards) {
        if (cards == null || cards.isEmpty()) {
            return;
        }
        List<Long> storeIds = cards.stream().map(card -> card.get("storeId"))
            .filter(Long.class::isInstance).map(Long.class::cast).distinct().toList();
        Map<Long, String> storeNames = storeIds.isEmpty() ? Map.of()
            : storeMapper.selectBatchIds(storeIds).stream().collect(Collectors.toMap(
                DistStore::getId, store -> Objects.toString(store.getStoreName(), "")));
        cards.forEach(card -> {
            sanitizeBusinessCard(card);
            Object storeId = card.get("storeId");
            card.put("storeName", storeId instanceof Long ? storeNames.get(storeId) : null);
        });
    }

    /**
     * 区域代理只需查看订单进度，因此统一脱敏客户姓名及上牌业务的车辆识别字段。
     * 若历史数据将手机号放在姓名字段中，则显示缺少姓名的提示，避免将手机号当姓名下发。
     */
    private Map<String, Object> sanitizeBusinessCard(Map<String, Object> card) {
        Object value = card.get("customerName");
        if (value instanceof String rawName) {
            card.put("customerName", maskRegionalCustomerName(rawName));
        }
        Object vin = card.get("vin");
        if (vin instanceof String rawVin) {
            card.put("vin", maskRegionalIdentifier(rawVin, 3, 4));
        }
        Object plateNo = card.get("plateNo");
        if (plateNo instanceof String rawPlateNo) {
            card.put("plateNo", maskRegionalIdentifier(rawPlateNo, 2, 1));
        }
        return card;
    }

    private String maskRegionalCustomerName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty() || "客户姓名待完善".equals(name) || "未填写".equals(name)) {
            return name;
        }
        if (name.matches("^1[3-9]\\d{9}$")) {
            return "客户姓名待完善";
        }
        int firstCharacterLength = Character.charCount(name.codePointAt(0));
        int characterCount = name.codePointCount(0, name.length());
        return name.substring(0, firstCharacterLength) + "*".repeat(Math.max(1, characterCount - 1));
    }

    private String maskRegionalIdentifier(String rawValue, int visiblePrefix, int visibleSuffix) {
        String value = rawValue == null ? "" : rawValue.trim();
        if (value.isEmpty() || "--".equals(value) || "未填写".equals(value)
            || "未上牌".equals(value) || "待上牌".equals(value)) {
            return value;
        }
        int characterCount = value.codePointCount(0, value.length());
        if (characterCount <= visiblePrefix + visibleSuffix + 1) {
            int firstCharacterLength = Character.charCount(value.codePointAt(0));
            return value.substring(0, firstCharacterLength) + "*".repeat(Math.max(1, characterCount - 1));
        }
        int prefixEnd = value.offsetByCodePoints(0, visiblePrefix);
        int suffixStart = value.offsetByCodePoints(value.length(), -visibleSuffix);
        return value.substring(0, prefixEnd)
            + "*".repeat(characterCount - visiblePrefix - visibleSuffix)
            + value.substring(suffixStart);
    }

    private Map<String, Object> baseBusinessCard(Long id, String type, String no, String status, Long amount,
                                                  java.util.Date created, java.util.Date updated) {
        Map<String, Object> result = new LinkedHashMap<>(); result.put("id", id); result.put("businessType", type);
        result.put("businessNo", no); result.put("status", status); result.put("amountCents", amount);
        result.put("createdAt", created); result.put("updatedAt", updated); return result;
    }

    /**
     * 订单型业务统一补充客户与车型快照，避免金融、保险、上牌卡片各自使用不同关联口径。
     * 订单信息可能因历史数据缺失而为空，此时仅保留原有业务字段，不影响列表查询。
     */
    private void enrichOrderCustomerAndVehicle(Map<String, Object> result, Long orderId) {
        if (orderId == null) {
            return;
        }
        CarOrder order = orderMapper.selectById(orderId);
        if (order != null) {
            enrichOrderCustomerAndVehicle(result, order);
        }
    }

    private void enrichOrderCustomerAndVehicle(Map<String, Object> result, CarOrder order) {
        result.put("storeId", order.getStoreId());
        Long customerUserId = order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
        if (customerUserId != null) {
            result.put("customerName", customerName(customerUserId));
        }
        CarOrderInfo orderInfo = orderInfoMapper.selectById(order.getId());
        if (orderInfo == null || orderInfo.getVariantId() == null) {
            return;
        }
        CarVariant variant = variantMapper.selectById(orderInfo.getVariantId());
        if (variant == null) {
            return;
        }
        CarModel model = variant.getModelId() == null ? null : modelMapper.selectById(variant.getModelId());
        String modelName = model == null ? "" : Objects.toString(model.getName(), "");
        String variantName = Objects.toString(variant.getName(), "");
        result.put("carModelName", (modelName + " " + variantName).trim());
    }

    private String customerName(Long customerUserId) {
        DistUser customer = userMapper.selectById(customerUserId);
        if (customer == null) {
            return "";
        }
        return Objects.toString(customer.getRealName(), "");
    }

    private void assertScopedOrder(AgentCompanyScopeService.Scope scope, CarOrder order) {
        if (order == null || order.getStoreId() == null || !scope.getStoreIds().contains(order.getStoreId())) {
            throw new com.ruoyi.common.exception.ServiceException("该业务不在当前代理辖区内");
        }
    }

    /**
     * 新版详情路由传业务主单 ID；旧版本曾传归属快照 ID。先按来源主键查找，
     * 未命中时才回退快照主键，并严格校验业务类型，避免同号记录串单。
     */
    private DistBusinessAttributionSnapshot resolveServiceSnapshot(String businessType, String sourceType, Long id) {
        DistBusinessAttributionSnapshot snapshot = attributionMapper.selectOne(
            new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
                .eq(DistBusinessAttributionSnapshot::getBusinessType, businessType)
                .eq(DistBusinessAttributionSnapshot::getSourceType, sourceType)
                .eq(DistBusinessAttributionSnapshot::getSourceId, id)
                .last("LIMIT 1"));
        if (snapshot != null) {
            return snapshot;
        }
        DistBusinessAttributionSnapshot legacy = attributionMapper.selectById(id);
        if (legacy == null) {
            throw new ServiceException("业务归属记录不存在");
        }
        if (!businessType.equals(legacy.getBusinessType()) || !sourceType.equals(legacy.getSourceType())) {
            throw new ServiceException("业务来源类型不匹配");
        }
        if (legacy.getSourceId() == null) {
            throw new ServiceException("业务归属记录缺少主单标识");
        }
        return legacy;
    }

    private void assertScopedSnapshot(AgentCompanyScopeService.Scope scope,
                                      DistBusinessAttributionSnapshot snapshot) {
        if (snapshot.getStoreId() == null || !scope.getStoreIds().contains(snapshot.getStoreId())) {
            throw new ServiceException("该业务不在当前代理辖区内");
        }
    }

    private void enrichChargingEquipment(Map<String, Object> result, DistChargingOrder order) {
        DistChargingStation station = order.getStationId() == null
            ? null : chargingStationMapper.selectById(order.getStationId());
        DistChargingPile pile = order.getPileId() == null
            ? null : chargingPileMapper.selectById(order.getPileId());
        result.put("stationName", station == null ? null : station.getStationName());
        result.put("pileName", pile == null ? null : pile.getPileName());
        result.put("pileNo", pile == null ? null : pile.getPileNo());
    }

    private List<Map<String, Object>> maintenanceItems(Long orderId) {
        return maintenanceOrderItemMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
                .eq(DistMaintenanceOrderItem::getOrderId, orderId)
                .orderByAsc(DistMaintenanceOrderItem::getId))
            .stream().map(item -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("serviceId", item.getServiceId());
                row.put("serviceName", item.getServiceName());
                row.put("quantity", item.getQuantity());
                row.put("estimatedDuration", item.getEstimatedDuration());
                row.put("priceCents", toCents(item.getPrice()));
                row.put("subtotalCents", toCents(item.getSubtotal()));
                return row;
            }).toList();
    }

    private Long toCents(BigDecimal amount) {
        return amount == null ? null : amount.movePointRight(2).longValue();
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

    private Map<String, Object> companyCard(DistCompany company, DistCompany parent,
                                             DistUser representative, Set<Long> storeIds,
                                             Map<Long, Long> orderCountByStore, Long currentCompanyId) {
        Map<String, Object> result = new LinkedHashMap<>();
        boolean direct = Objects.equals(company.getParentId(), currentCompanyId);
        long orderCount = storeIds.stream().mapToLong(id -> orderCountByStore.getOrDefault(id, 0L)).sum();
        result.put("companyId", company.getId());
        result.put("parentCompanyId", company.getParentId());
        result.put("parentCompanyName", parent == null ? "" : parent.getCompanyName());
        result.put("companyName", company.getCompanyName());
        result.put("shortName", Objects.toString(company.getShortName(), ""));
        result.put("companyType", company.getCompanyType());
        result.put("companyTypeName", companyTypeName(company.getCompanyType()));
        result.put("regionText", regionText(company));
        result.put("representativeUserId", representative == null ? null : representative.getId());
        result.put("representativeName", representative == null ? "" :
            Objects.toString(representative.getRealName(), Objects.toString(representative.getUsername(), "")));
        result.put("representativePhone", representative == null ? "" : representative.getPhone());
        result.put("storeCount", storeIds.size());
        result.put("orderCount", orderCount);
        result.put("direct", direct);
        result.put("canOpenDirectDetail", direct && representative != null && !"store".equals(company.getCompanyType()));
        return result;
    }

    private boolean companyMatches(Map<String, Object> company, String keyword) {
        if (keyword == null || keyword.isBlank()) return true;
        String normalized = keyword.trim().toLowerCase(Locale.ROOT);
        return List.of("companyName", "shortName", "representativeName", "representativePhone")
            .stream().map(key -> Objects.toString(company.get(key), "").toLowerCase(Locale.ROOT))
            .anyMatch(value -> value.contains(normalized));
    }

    private boolean isCompanyRepresentative(DistCompany company, DistUser user) {
        if (user.getRoleType() == null) return false;
        return switch (company.getCompanyType()) {
            case "province" -> user.getRoleType() == DistUserRoleType.PROVINCE_AGENT;
            case "city" -> user.getRoleType() == DistUserRoleType.CITY_AGENT;
            case "district" -> user.getRoleType() == DistUserRoleType.DISTRICT_AGENT;
            case "store" -> user.getRoleType() == DistUserRoleType.STORE;
            default -> false;
        };
    }

    private String companyTypeName(String type) {
        return switch (Objects.toString(type, "")) {
            case "group" -> "集团公司";
            case "province" -> "省级分公司";
            case "city" -> "市级分公司";
            case "district" -> "区县分公司";
            case "store" -> "门店分公司";
            default -> "分公司";
        };
    }

    private int companyTypeOrder(String type) {
        return switch (Objects.toString(type, "")) {
            case "province" -> 1;
            case "city" -> 2;
            case "district" -> 3;
            case "store" -> 4;
            default -> 5;
        };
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
