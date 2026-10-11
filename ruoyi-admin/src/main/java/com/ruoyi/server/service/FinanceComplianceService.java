package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.ruoyi.server.service.impl.DistBusinessAttributionSnapshotServiceImpl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarVehicle;
import com.ruoyi.server.entity.domain.DistAccessoryOrder;
import com.ruoyi.server.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.server.entity.domain.DistChargingOrder;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.server.entity.domain.DistDividendBatch;
import com.ruoyi.server.entity.domain.DistDividendBatchItem;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistFinanceSettlement;
import com.ruoyi.server.entity.domain.DistIncomeAllocation;
import com.ruoyi.server.entity.domain.DistProfitItem;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistTaxAssessment;
import com.ruoyi.server.entity.domain.DistTaxRule;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.dto.FixedNewCarCommissionRuleDTO;
import com.ruoyi.server.entity.dto.DividendBatchCreateDTO;
import com.ruoyi.server.entity.dto.DividendBatchItemTaxAdjustDTO;
import com.ruoyi.server.entity.dto.IncomeAllocationQueryDTO;
import com.ruoyi.server.entity.dto.ProfitItemQueryDTO;
import com.ruoyi.server.entity.dto.ProfitItemSaveDTO;
import com.ruoyi.server.entity.dto.TaxRuleSaveDTO;
import com.ruoyi.server.entity.vo.DividendBatchItemVO;
import com.ruoyi.server.entity.vo.DividendBatchVO;
import com.ruoyi.server.entity.vo.IncomeAllocationVO;
import com.ruoyi.server.entity.vo.MonthlyDividendVO;
import com.ruoyi.server.entity.vo.ProfitItemVO;
import com.ruoyi.server.entity.vo.ProfitStatisticsVO;
import com.ruoyi.server.entity.vo.VehicleProfitVO;
import com.ruoyi.server.utils.AppDateRangeUtils;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.AccessoryOrderStatus;
import com.ruoyi.server.enums.ChargingBillingMode;
import com.ruoyi.server.enums.MaintenanceOrderStatus;
import com.ruoyi.server.enums.OrderStatus;
import com.ruoyi.server.enums.RescueOrderStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarVehicleMapper;
import com.ruoyi.server.mapper.DistDividendBatchItemMapper;
import com.ruoyi.server.mapper.DistDividendBatchMapper;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderItemMapper;
import com.ruoyi.server.mapper.DistIncomeAllocationMapper;
import com.ruoyi.server.mapper.DistProfitItemMapper;
import com.ruoyi.server.mapper.DistTaxAssessmentMapper;
import com.ruoyi.server.mapper.DistTaxRuleMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.ruoyi.common.utils.bean.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 利润、固定分佣、区域月度分红和核税的统一业务服务。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FinanceComplianceService {

    private static final Set<String> PROFIT_CATEGORIES = Set.of(
        "vehicle_margin", "insurance", "insurance_rebate", "finance_rebate", "license", "gps", "customer_service", "purchase_tax", "decoration",
        "maintenance_product", "onsite_maintenance", "road_rescue", "charging", "accessory",
        "manual_adjustment");
    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_ELIGIBLE = "eligible";
    private static final String STATUS_BATCHED = "batched";
    private static final String STATUS_SETTLED = "settled";
    private static final String STATUS_REVERSED = "reversed";

    private final FinanceSensitiveAccessPolicy accessPolicy;
    private final DistProfitItemMapper profitItemMapper;
    private final DistIncomeAllocationMapper allocationMapper;
    private final DistDividendBatchMapper dividendBatchMapper;
    private final DistDividendBatchItemMapper dividendBatchItemMapper;
    private final DistTaxRuleMapper taxRuleMapper;
    private final DistTaxAssessmentMapper taxAssessmentMapper;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistAccessoryOrderItemMapper accessoryOrderItemMapper;
    private final DistMaintenanceOrderItemMapper maintenanceOrderItemMapper;
    private final DistUserMapper distUserMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final CarVehicleMapper carVehicleMapper;
    private final ICarOrderService carOrderService;
    private final IDistAccessoryOrderService accessoryOrderService;
    private final IDistChargingOrderService chargingOrderService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistBusinessAttributionSnapshotService attributionSnapshotService;
    private final ObjectMapper objectMapper;
    /** 新增团队分红追偿能力采用可选字段注入，兼容旧测试与旧构造调用。 */
    @Autowired
    private TeamDividendRecoveryService teamDividendRecoveryService;
    @Autowired
    private CommissionRecoveryService commissionRecoveryService;
    @Autowired
    private IDistIncomeCompatibilityDecisionService incomeCompatibilityService;
    /** 推荐人和来源门店取自下单时冻结的荐车记录，不按当前组织关系回溯改派佣金。 */
    @Autowired
    private IDistReferralRecordService referralRecordService;
    /** 门店行锁用于串行化第 N 单并发达标、取消与门店里程碑重算。 */
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired private MoneySourceEnvironmentService moneySourceEnvironment;
    public IPage<ProfitItemVO> listProfitItems(ProfitItemQueryDTO query) {
        accessPolicy.assertFinanceAccess();
        ProfitItemQueryDTO safe = query == null ? new ProfitItemQueryDTO() : query;
        LambdaQueryWrapper<DistProfitItem> wrapper = new LambdaQueryWrapper<DistProfitItem>()
            .eq(safe.getCarOrderId() != null, DistProfitItem::getCarOrderId, safe.getCarOrderId())
            .eq(safe.getVehicleId() != null, DistProfitItem::getVehicleId, safe.getVehicleId())
            .eq(StringUtils.isNotEmpty(safe.getSourceType()), DistProfitItem::getSourceType, safe.getSourceType())
            .eq(safe.getSourceId() != null, DistProfitItem::getSourceId, safe.getSourceId())
            .eq(StringUtils.isNotEmpty(safe.getCategory()), DistProfitItem::getCategory, safe.getCategory())
            .eq(StringUtils.isNotEmpty(safe.getItemStatus()), DistProfitItem::getItemStatus, safe.getItemStatus())
            .ge(safe.getBeginTime() != null, DistProfitItem::getOccurredTime, safe.getBeginTime())
            .le(safe.getEndTime() != null, DistProfitItem::getOccurredTime, safe.getEndTime())
            .orderByDesc(DistProfitItem::getOccurredTime)
            .orderByDesc(DistProfitItem::getId);
        if (StringUtils.isEmpty(safe.getCategory())) {
            // 旧 insurance_rebate 仅保留作历史核对，默认利润列表不再把它混入当前保险收入。
            wrapper.ne(DistProfitItem::getCategory, "insurance_rebate");
        }
        return profitItemMapper.selectPage(new Page<>(PageUtils.normalizePageNum(safe.getPageNum()),
            PageUtils.normalizePageSize(safe.getPageSize(), 20, 200)), wrapper).convert(this::toProfitItemVO);
    }

    /** 按利润事实汇总；缺少成本的草稿只计入资料缺口，不把未知成本当作零。 */
    public ProfitStatisticsVO getProfitStatistics(ProfitItemQueryDTO query) {
        accessPolicy.assertFinanceAccess();
        return calculateProfitStatistics(query);
    }

    /** 财务总览复用统计时不重复执行权限检查。 */
    public ProfitStatisticsVO getProfitStatisticsSnapshot(ProfitItemQueryDTO query) {
        return calculateProfitStatistics(query);
    }

    private ProfitStatisticsVO calculateProfitStatistics(ProfitItemQueryDTO query) {
        ProfitItemQueryDTO safe = query == null ? new ProfitItemQueryDTO() : query;
        LambdaQueryWrapper<DistProfitItem> wrapper = new LambdaQueryWrapper<DistProfitItem>()
            .eq(safe.getCarOrderId() != null, DistProfitItem::getCarOrderId, safe.getCarOrderId())
            .eq(safe.getVehicleId() != null, DistProfitItem::getVehicleId, safe.getVehicleId())
            .eq(StringUtils.isNotEmpty(safe.getSourceType()), DistProfitItem::getSourceType, safe.getSourceType())
            .eq(safe.getSourceId() != null, DistProfitItem::getSourceId, safe.getSourceId())
            .eq(StringUtils.isNotEmpty(safe.getCategory()), DistProfitItem::getCategory, safe.getCategory())
            .eq(StringUtils.isNotEmpty(safe.getItemStatus()), DistProfitItem::getItemStatus, safe.getItemStatus())
            .ge(safe.getBeginTime() != null, DistProfitItem::getOccurredTime, safe.getBeginTime())
            .le(safe.getEndTime() != null, DistProfitItem::getOccurredTime, safe.getEndTime())
            .ne(DistProfitItem::getItemStatus, STATUS_REVERSED);
        if (StringUtils.isEmpty(safe.getCategory())) {
            // 默认总览遵循新口径；指定“保险返佣（历史）”分类时仍允许财务单独核对旧数据。
            wrapper.ne(DistProfitItem::getCategory, "insurance_rebate");
        }
        List<DistProfitItem> items = profitItemMapper.selectList(wrapper);
        long revenue = 0L, directCost = 0L, tax = 0L, commission = 0L, passThrough = 0L;
        long gross = 0L, net = 0L, confirmedNet = 0L;
        long confirmed = 0L, draft = 0L, incomplete = 0L;
        for (DistProfitItem item : items) {
            long itemRevenue = safeLong(item.getRevenueCents());
            long itemCost = safeLong(item.getCostCents());
            long itemTax = safeLong(item.getBusinessTaxCents());
            long itemCommission = safeLong(item.getCommissionExpenseCents());
            revenue += itemRevenue;
            directCost += itemCost;
            tax += itemTax;
            commission += itemCommission;
            passThrough += safeLong(item.getPassThroughCents());
            if ("confirmed".equals(item.getItemStatus())) confirmed++;
            if ("draft".equals(item.getItemStatus())) draft++;
            if (item.getRevenueCents() == null || item.getCostCents() == null) {
                incomplete++;
                continue;
            }
            long itemNet = itemRevenue - itemCost - itemTax - itemCommission;
            gross += itemRevenue - itemCost;
            net += itemNet;
            if ("confirmed".equals(item.getItemStatus())) confirmedNet += itemNet;
        }
        ProfitStatisticsVO result = new ProfitStatisticsVO();
        result.setItemCount((long) items.size());
        result.setConfirmedItemCount(confirmed);
        result.setDraftItemCount(draft);
        result.setIncompleteItemCount(incomplete);
        result.setRevenueCents(revenue);
        result.setDirectCostCents(directCost);
        result.setBusinessTaxCents(tax);
        result.setCommissionExpenseCents(commission);
        result.setPassThroughCents(passThrough);
        result.setGrossProfitCents(gross);
        result.setNetProfitCents(net);
        result.setConfirmedNetProfitCents(confirmedNet);
        result.setCaliberRemark(incomplete > 0 ? "缺少直接成本的利润项不计入净利润，请先补录后确认。" : "金额单位为分，草稿不代表已结算。");
        return result;
    }

    public VehicleProfitVO getVehicleProfit(Long orderId) {
        accessPolicy.assertFinanceAccess();
        if (orderId == null) {
            throw new ServiceException("购车订单ID不能为空");
        }
        List<DistProfitItem> items = profitItemMapper.selectList(new LambdaQueryWrapper<DistProfitItem>()
            .eq(DistProfitItem::getCarOrderId, orderId)
            // 保险利润以独立保单利润项呈现；历史 insurance_rebate 也不能继续混入购车利润。
            .notIn(DistProfitItem::getCategory, "insurance", "insurance_rebate")
            .ne(DistProfitItem::getItemStatus, STATUS_REVERSED)
            .orderByAsc(DistProfitItem::getOccurredTime).orderByAsc(DistProfitItem::getId));
        long revenue = sum(items, DistProfitItem::getRevenueCents);
        long cost = sum(items, DistProfitItem::getCostCents);
        long marginBase = sum(items, DistProfitItem::getMarginBaseCents);
        long businessTax = sum(items, DistProfitItem::getBusinessTaxCents);
        long passThrough = sum(items, DistProfitItem::getPassThroughCents);
        long payout = sum(items, DistProfitItem::getCommissionExpenseCents);
        boolean costsComplete = !items.isEmpty() && items.stream().allMatch(item ->
            item.getRevenueCents() != null && item.getCostCents() != null);
        Long gross = costsComplete ? revenue - cost : null;
        Long net = costsComplete ? gross - payout - businessTax : null;
        Long vehicleId = items.stream().map(DistProfitItem::getVehicleId).filter(Objects::nonNull).findFirst().orElse(null);
        boolean complete = !items.isEmpty() && costsComplete
            && items.stream().allMatch(item -> "confirmed".equals(item.getItemStatus()));
        return VehicleProfitVO.builder()
            .carOrderId(orderId).vehicleId(vehicleId).revenueCents(revenue).costCents(cost)
            .businessTaxCents(businessTax).commissionExpenseCents(payout).passThroughCents(passThrough)
            .grossProfitCents(gross).payoutExpenseCents(payout).netProfitCents(net)
            .marginBaseCents(marginBase).grossMarginRate(rate(gross == null ? 0L : gross, marginBase))
            .netMarginRate(rate(net == null ? 0L : net, marginBase))
            .complete(complete).items(items.stream().map(this::toProfitItemVO).toList()).build();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveProfitItem(ProfitItemSaveDTO dto) {
        accessPolicy.assertFinanceAccess();
        validateProfitCategory(dto.getCategory());
        if (dto.getCarOrderId() != null && carOrderService.getById(dto.getCarOrderId()) == null) {
            throw new ServiceException("关联购车订单不存在");
        }
        if (dto.getVehicleId() != null && carVehicleMapper.selectById(dto.getVehicleId()) == null) {
            throw new ServiceException("关联实车不存在");
        }
        String operator = SecurityUtils.getUsername();
        if (dto.getId() != null) {
            DistProfitItem existing = profitItemMapper.selectById(dto.getId());
            if (existing == null || !"draft".equals(existing.getItemStatus())) {
                throw new ServiceException("仅草稿利润项允许直接修改，确认后请通过调整或冲正修正");
            }
            copyProfitFields(dto, existing);
            existing.setUpdateBy(operator);
            profitItemMapper.updateById(existing);
            return existing.getId();
        }
        DistProfitItem item = new DistProfitItem();
        item.setIdempotencyKey("manual:" + IdUtils.fastSimpleUUID());
        copyProfitFields(dto, item);
        item.setEntryMode("manual");
        item.setItemStatus("draft");
        item.setCreateBy(operator);
        profitItemMapper.insert(item);
        return item.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmProfitItem(Long id, String reason) {
        accessPolicy.assertFinanceAccess();
        DistProfitItem item = profitItemMapper.selectById(id);
        if (item == null || !"draft".equals(item.getItemStatus())) {
            throw new ServiceException("利润项不存在或当前状态不能确认");
        }
        if (item.getRevenueCents() == null || item.getCostCents() == null) {
            throw new ServiceException("利润项缺少收入或直接成本，补录完成后才能确认");
        }
        String operator = SecurityUtils.getUsername();
        long commission = "vehicle_margin".equals(item.getCategory()) && item.getCarOrderId() != null
            ? allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
                    .eq(DistIncomeAllocation::getOrderId, item.getCarOrderId())
                    .and(q -> q.isNull(DistIncomeAllocation::getSourceType)
                        .or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
                    .ne(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED))
                .stream().mapToLong(row -> safeLong(row.getAdjustedAmountCents())).sum()
            : safeLong(item.getCommissionExpenseCents());
        int updated = profitItemMapper.update(null, new LambdaUpdateWrapper<DistProfitItem>()
            .eq(DistProfitItem::getId, id).eq(DistProfitItem::getItemStatus, "draft")
            .set(DistProfitItem::getItemStatus, "confirmed")
            .set(DistProfitItem::getCommissionExpenseCents, commission)
            .set(DistProfitItem::getConfirmedBy, operator)
            .set(DistProfitItem::getConfirmedTime, LocalDateTime.now())
            .set(DistProfitItem::getRemark, reason)
            .set(DistProfitItem::getUpdateBy, operator));
        if (updated != 1) {
            throw new ServiceException("利润项不存在或当前状态不能确认");
        }
        if ("vehicle_margin".equals(item.getCategory()) && item.getCarOrderId() != null) {
            releaseCarOrderAllocations(item.getCarOrderId(), id);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void reverseProfitItem(Long id, String reason) {
        accessPolicy.assertFinanceAccess();
        String operator = SecurityUtils.getUsername();
        DistProfitItem existing = profitItemMapper.selectById(id);
        if (existing == null || !"confirmed".equals(existing.getItemStatus())) {
            throw new ServiceException("仅已确认且未冲正的利润项允许冲正");
        }
        List<DistIncomeAllocation> linkedAllocations = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getProfitItemId, id));
        List<Long> linkedLedgerIds = new ArrayList<>(linkedAllocations.stream().map(DistIncomeAllocation::getLedgerId)
            .filter(Objects::nonNull).toList());
        linkedLedgerIds.addAll(ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getProfitItemId, id))
            .stream().map(DistFinanceLedger::getId).filter(Objects::nonNull).toList());
        linkedLedgerIds = linkedLedgerIds.stream().distinct().toList();
        if (!linkedLedgerIds.isEmpty()) {
            boolean withdrawalInFlight = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                    .in(DistFinanceLedger::getId, linkedLedgerIds)
                    .in(DistFinanceLedger::getLedgerStatus, "settled", "withdrawing", "withdrawn"))
                .stream().findAny().isPresent();
            if (withdrawalInFlight) {
                throw new ServiceException("关联佣金已结算或进入提现流程，请先完成追偿/调整后再冲正利润");
            }
        }
        int updated = profitItemMapper.update(null, new LambdaUpdateWrapper<DistProfitItem>()
            .eq(DistProfitItem::getId, id).eq(DistProfitItem::getItemStatus, "confirmed")
            .set(DistProfitItem::getItemStatus, STATUS_REVERSED)
            .set(DistProfitItem::getReversalReason, reason)
            .set(DistProfitItem::getReversedBy, operator)
            .set(DistProfitItem::getReversedTime, LocalDateTime.now())
            .set(DistProfitItem::getUpdateBy, operator));
        if (updated != 1) {
            throw new ServiceException("仅已确认且未冲正的利润项允许冲正");
        }
        Set<Long> draftBatchIds = new HashSet<>();
        for (DistIncomeAllocation allocation : linkedAllocations) {
            if (STATUS_BATCHED.equals(allocation.getAllocationStatus()) && allocation.getBatchId() != null) {
                draftBatchIds.add(allocation.getBatchId());
            }
            allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getId, allocation.getId())
                .ne(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED)
                .set(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED)
                .set(DistIncomeAllocation::getRemark, "关联利润项已冲正: " + reason)
                .set(DistIncomeAllocation::getUpdateBy, operator));
        }
        if (!linkedLedgerIds.isEmpty()) {
            ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                .in(DistFinanceLedger::getId, linkedLedgerIds)
                .notIn(DistFinanceLedger::getLedgerStatus, "settled", "withdrawing", "withdrawn", STATUS_REVERSED)
                .set(DistFinanceLedger::getLedgerStatus, STATUS_REVERSED)
                .set(DistFinanceLedger::getReversalReason, "关联利润项已冲正: " + reason)
                .set(DistFinanceLedger::getReversedBy, operator)
                .set(DistFinanceLedger::getReversedTime, LocalDateTime.now()));
        }
        for (Long batchId : draftBatchIds) {
            refreshDividendDraftTotals(batchId, operator);
        }
    }

    /** 购车资金或交付事件触发时，幂等刷新固定收益归属和车辆收入草稿。 */
    @Transactional(rollbackFor = Exception.class)
    public void syncCarOrder(Long orderId) {
        CarOrder order = carOrderService.getById(orderId);
        if (order == null || !("new_car".equals(order.getOrderType()) || "used_car".equals(order.getOrderType()))) {
            return;
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", orderId);
        // 上线前的二手车没有冻结计佣模式；保留旧订单现状，不借新规则补发收益或新建利润草稿。
        if ("used_car".equals(order.getOrderType()) && !hasFrozenUsedCarCommissionRule(snapshot)) {
            return;
        }
        if (order.getCancelledTime() != null || CarOrderStatus.CANCELED.equals(order.getOrderStatus())
            || Boolean.FALSE.equals(order.getCommissionEligible())) {
            invalidateCarOrderAllocations(order);
            return;
        }
        upsertVehicleRevenueDraft(order);
        if (snapshot == null) {
            return;
        }
        // 新订单必须读取创建时冻结的金额与开关。只有字段上线前的存量订单会在首次同步时补齐一次，
        // 之后同样不再读取当前配置，从而保证规则变更只影响新订单。
        String commissionMode = snapshot.getCommissionMode();
        if (commissionMode == null || "review_required".equals(commissionMode)) {
            // 归属模式未知时不以当前配置补发佣金；财务预检报告会列出该订单待人工核定。
            return;
        }
        FixedNewCarCommissionRuleDTO fixedRule = attributionSnapshotService.readFixedCommissionRule(snapshot);
        if ("fixed".equals(commissionMode) && fixedRule == null) {
            return;
        }
        Map<String, DistBusinessAttributionSnapshotServiceImpl.AttributionNode> nodes = attributionSnapshotService
            .readNodes(snapshot).stream().collect(Collectors.toMap(
                DistBusinessAttributionSnapshotServiceImpl.AttributionNode::getLevelKey, Function.identity(), (left, right) -> left));
        boolean eligible = isCarOrderEligible(order);
        String ruleVersion = fixedRule == null
            ? "LEGACY-MANAGER:" + (snapshot.getRuleVersion() == null ? "UNKNOWN" : snapshot.getRuleVersion())
            : fixedRule.getRuleVersion();
        DistBusinessAttributionSnapshotServiceImpl.AttributionNode salesman = nodes.get(IDistBusinessAttributionSnapshotService.LEVEL_SALESMAN);
        DistBusinessAttributionSnapshotServiceImpl.AttributionNode store = nodes.get(IDistBusinessAttributionSnapshotService.LEVEL_STORE);
        boolean agentDirect = IDistBusinessAttributionSnapshotService.MODE_AGENT_DIRECT.equals(snapshot.getAttributionMode());
        boolean storeDirect = IDistBusinessAttributionSnapshotService.MODE_STORE_DIRECT.equals(snapshot.getAttributionMode());
        boolean hasSalesman = isEligibleNode(salesman);
        DirectCommissionRecipient directCommissionRecipient = resolveDirectCommissionRecipient(order.getId(), snapshot);
        if ("fixed".equals(commissionMode) && fixedRule != null) {
            if (agentDirect) {
                // 代理直推订单使用冻结的代理个人奖；履约门店只取得履约收益，不计入门店直推。
                upsertAllocation(order, store, "store", "store_fulfillment",
                    fixedRule.getStoreAssistRewardCents(), "beneficiary_order", "order", eligible, ruleVersion, snapshot);
            } else if (directCommissionRecipient != null
                && "salesman".equals(directCommissionRecipient.roleLevel())) {
                upsertAllocation(order, directCommissionRecipient.userId(), directCommissionRecipient.storeId(),
                    "salesman", "salesman_direct", fixedRule.getSalesmanDirectRewardCents(),
                    "beneficiary_order", "order", eligible, ruleVersion, snapshot);
                if (isEligibleNode(store)) {
                    upsertAllocation(order, store, "store", "store_assist",
                        fixedRule.getStoreAssistRewardCents(), "beneficiary_order", "order", eligible, ruleVersion, snapshot);
                }
            } else if (directCommissionRecipient != null
                && "store".equals(directCommissionRecipient.roleLevel())) {
                upsertAllocation(order, directCommissionRecipient.userId(), directCommissionRecipient.storeId(),
                    "store", "store_direct", fixedRule.getStoreDirectRewardCents(),
                    "beneficiary_order", "order", eligible, ruleVersion, snapshot);
            } else {
                upsertAllocation(order, store, "store", "store_direct",
                    fixedRule.getStoreDirectRewardCents(), "beneficiary_order", "order", eligible, ruleVersion, snapshot);
                // 没有明确推荐人的订单按本次履约门店归属直推固定奖励；门店协作奖沿用已有规则。
                if (hasSalesman) {
                    upsertAllocation(order, store, "store", "store_assist",
                        fixedRule.getStoreAssistRewardCents(), "beneficiary_order", "order", eligible, ruleVersion, snapshot);
                }
            }
            upsertAllocation(order, nodes.get(IDistBusinessAttributionSnapshotService.LEVEL_PROVINCE), "province",
                "region_dividend", fixedRule.getProvinceCarDividendCents(), "finance_only", "monthly", eligible, ruleVersion, snapshot);
            upsertAllocation(order, nodes.get(IDistBusinessAttributionSnapshotService.LEVEL_CITY), "city",
                "region_dividend", fixedRule.getCityCarDividendCents(), "finance_only", "monthly", eligible, ruleVersion, snapshot);
            upsertAllocation(order, nodes.get(IDistBusinessAttributionSnapshotService.LEVEL_DISTRICT), "district",
                "region_dividend", fixedRule.getDistrictCarDividendCents(), "finance_only", "monthly", eligible, ruleVersion, snapshot);
        }

        DistBusinessAttributionSnapshotServiceImpl.AttributionNode manager = nodes.get(IDistBusinessAttributionSnapshotService.LEVEL_MANAGER_SCOPE);
        Long directPromoterId = snapshot.getDirectPromoterUserId() != null
            ? snapshot.getDirectPromoterUserId()
            : (snapshot.getBuyerUserId() != null ? snapshot.getBuyerUserId()
                : (isEligibleNode(salesman) ? salesman.getBeneficiaryUserId() : null));
        // 主管奖沿用原受益范围和“本人直推不重复拿主管奖”规则，但只建立一笔待生效归属；
        // 订金事件不再建立现金奖励，百分比与固定金额模式共用本归属。
        Long managerRewardCents = fixedRule == null
            ? legacyManagerRewardCents(order.getId(), manager == null ? null : manager.getBeneficiaryUserId())
            : fixedRule.getManagerRewardCents();
        boolean managerBonusCompatible = managerRewardCents != null && managerRewardCents > 0
            && isManagerAllocationEligible(manager)
            && (incomeCompatibilityService == null
                ? !Objects.equals(manager.getBeneficiaryUserId(), directPromoterId)
                : incomeCompatibilityService.decide(order.getId(), manager.getBeneficiaryUserId(),
                    "manager_bonus", directPromoterId));
        if (!agentDirect && !storeDirect && managerBonusCompatible) {
            upsertAllocation(order, manager, "manager", "manager", managerRewardCents,
                "beneficiary_order", "order", eligible, ruleVersion, snapshot);
        }
        // 车辆订单完成并交付后即可释放逐单佣金；利润项仍按现有规则参与门店里程碑核算。
        if (eligible) {
            DistProfitItem confirmedVehicleProfit = profitItemMapper.selectOne(
                new LambdaQueryWrapper<DistProfitItem>()
                    .eq(DistProfitItem::getCarOrderId, order.getId())
                    .eq(DistProfitItem::getCategory, "vehicle_margin")
                    .eq(DistProfitItem::getItemStatus, "confirmed")
                    .last("LIMIT 1"), false);
            releaseCarOrderAllocations(order.getId(),
                confirmedVehicleProfit == null ? null : confirmedVehicleProfit.getId());
        }
    }

    /**
     * 补偿已生效但尚未关联现金台账的逐单收益归属。
     *
     * <p>正常流程由订单事件调用 {@link #syncCarOrder(Long)} 完成。本方法处理已完成订单上
     * {@code pending} 或 {@code eligible} 且未关联台账的逐单归属；仅当原订单满足合同、付款、交付和
     * 完成条件时，才会将待生效归属转为可结算并创建台账。金额和归属快照始终沿用下单时冻结值，不重新读取当前分佣规则。</p>
     *
     * @return 本次成功关联台账的收益归属条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int reconcileUnledgeredOrderAllocations() {
        return reconcileUnledgeredOrderAllocations(null);
    }

    private int reconcileUnledgeredOrderAllocations(Long allocationId) {
        List<DistIncomeAllocation> candidates = allocationMapper.selectList(
            new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(allocationId != null, DistIncomeAllocation::getId, allocationId)
                .eq(DistIncomeAllocation::getSettlementMode, "order")
                .eq(DistIncomeAllocation::getVisibilityScope, "beneficiary_order")
                .and(q -> q.isNull(DistIncomeAllocation::getSourceType)
                    .or().in(DistIncomeAllocation::getSourceType, "car_order_commission", "car_order"))
                .in(DistIncomeAllocation::getRoleLevel, "salesman", "store", "manager")
                .in(DistIncomeAllocation::getAllocationStatus, STATUS_PENDING, STATUS_ELIGIBLE)
                .isNull(DistIncomeAllocation::getLedgerId)
                .isNull(DistIncomeAllocation::getBatchId)
                .isNull(DistIncomeAllocation::getBatchItemId)
                .gt(DistIncomeAllocation::getAdjustedAmountCents, 0L)
                .last("LIMIT 200"));
        if (candidates == null || candidates.isEmpty()) {
            return 0;
        }

        int repaired = 0;
        for (DistIncomeAllocation allocation : candidates) {
            // 查询条件负责缩小扫描范围，这里的再次校验用于应对并发更新或历史脏数据，
            // 避免已关联、已冲正、非正向金额被补偿为新的现金台账。
            if (!(STATUS_PENDING.equals(allocation.getAllocationStatus())
                    || STATUS_ELIGIBLE.equals(allocation.getAllocationStatus()))
                || allocation.getLedgerId() != null
                || allocation.getAdjustedAmountCents() == null
                || allocation.getAdjustedAmountCents() <= 0L) {
                log.warn("跳过状态或金额不符合条件的收益归属补偿，allocationId={}, status={}, ledgerId={}, amount={}",
                    allocation.getId(), allocation.getAllocationStatus(), allocation.getLedgerId(),
                    allocation.getAdjustedAmountCents());
                continue;
            }
            CarOrder order = allocation.getOrderId() == null ? null : carOrderService.getById(allocation.getOrderId());
            if (order == null) {
                log.warn("跳过缺少来源订单的收益归属补偿，allocationId={}, orderId={}",
                    allocation.getId(), allocation.getOrderId());
                continue;
            }
            if (!isCarOrderEligible(order)) {
                log.warn("跳过订单状态未满足生效条件的收益归属补偿，allocationId={}, orderId={}, orderStatus={}",
                    allocation.getId(), allocation.getOrderId(), order.getOrderStatus());
                continue;
            }
            if (StringUtils.isEmpty(allocation.getAttributionSnapshotJson())) {
                log.warn("跳过缺少归属快照的收益归属补偿，allocationId={}, orderId={}",
                    allocation.getId(), allocation.getOrderId());
                continue;
            }

            if (STATUS_PENDING.equals(allocation.getAllocationStatus())) {
                int activated = allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                    .eq(DistIncomeAllocation::getId, allocation.getId())
                    .eq(DistIncomeAllocation::getAllocationStatus, STATUS_PENDING)
                    .isNull(DistIncomeAllocation::getLedgerId)
                    .set(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
                    .set(DistIncomeAllocation::getEligibleTime,
                        order.getDeliveredTime() == null ? LocalDateTime.now() : order.getDeliveredTime())
                    .set(DistIncomeAllocation::getUpdateBy, "finance-reconcile"));
                if (activated != 1) {
                    allocation = allocationMapper.selectById(allocation.getId());
                    if (allocation == null || !STATUS_ELIGIBLE.equals(allocation.getAllocationStatus())
                        || allocation.getLedgerId() != null) {
                        continue;
                    }
                }
            }

            DistFinanceLedger ledger = createNetLedger("commission", order.getOrderType(), "income_allocation",
                allocation.getId(), allocation.getOrderNo(), allocation.getBeneficiaryUserId(),
                allocation.getBeneficiaryName(), allocation.getStoreId(), allocation.getAdjustedAmountCents(),
                allocation.getEligibleTime() == null ? order.getDeliveredTime() : allocation.getEligibleTime(),
                allocation.getAttributionSnapshotJson(), "available");
            if (ledger.getId() == null || STATUS_REVERSED.equals(ledger.getLedgerStatus())) {
                log.warn("跳过已冲正或无主键的收益台账关联，allocationId={}, ledgerId={}",
                    allocation.getId(), ledger.getId());
                continue;
            }
            int updated = allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getId, allocation.getId())
                .eq(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
                .isNull(DistIncomeAllocation::getLedgerId)
                .set(DistIncomeAllocation::getLedgerId, ledger.getId())
                .set(DistIncomeAllocation::getUpdateBy, "finance-reconcile"));
            repaired += updated;
        }
        return repaired;
    }

    /** 读取已释放但尚未结算的门店/业务员固定直推佣金，供有界补偿任务投递自动核税事件。 */
    public List<DistIncomeAllocation> listDirectCommissionSettlementCandidates(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getSourceType, "car_order_commission")
            .eq(DistIncomeAllocation::getSettlementMode, "order")
            .eq(DistIncomeAllocation::getVisibilityScope, "beneficiary_order")
            .in(DistIncomeAllocation::getBenefitType, "store_direct", "salesman_direct")
            .eq(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
            .isNotNull(DistIncomeAllocation::getLedgerId)
            .gt(DistIncomeAllocation::getAdjustedAmountCents, 0L)
            .orderByAsc(DistIncomeAllocation::getId)
            .last("LIMIT " + safeLimit));
    }

    /**
     * 将现有订单中能够直接证明的实收金额导入利润草稿。采购、渠道和履约成本缺失时保持 null，
     * 不根据门店、人员关系或分佣金额反推成本；无法明确关联车辆的订单保留为独立业务利润。
     */
    @Transactional(rollbackFor = Exception.class)
    public void syncIndependentProfitDrafts() {
        for (DistAccessoryOrder order : accessoryOrderService.list()) {
            if (order.getPaidAt() != null && order.getPayAmount() != null
                && order.getPayAmount().compareTo(BigDecimal.ZERO) > 0
                && !AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())) {
                CostSnapshot costs = accessoryCost(order.getId());
                upsertRevenueDraft("accessory", "accessory_order", order.getId(), order.getOrderNo(), null, null,
                    yuanToCents(order.getPayAmount()), costs.cents(), costs.remark(), order.getPaidAt());
            }
        }
        for (DistChargingOrder order : chargingOrderService.list()) {
            if (OrderStatus.COMPLETED.equals(order.getOrderStatus()) && order.getPayStatus() != null
                && order.getPayStatus().getCode() == 1 && order.getTotalAmount() != null
                && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                CostSnapshot costs = chargingCost(order);
                upsertRevenueDraft("charging", "charging_order", order.getId(), order.getOrderNo(), null, null,
                    yuanToCents(order.getTotalAmount()), costs.cents(), costs.remark(), order.getPayTime());
            }
        }
        for (DistMaintenanceOrder order : maintenanceOrderService.list()) {
            if (MaintenanceOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())
                && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                CostSnapshot costs = maintenanceCost(order.getId());
                upsertRevenueDraft("onsite_maintenance", "maintenance_order", order.getId(), order.getOrderNo(),
                    null, null, yuanToCents(order.getTotalAmount()), costs.cents(), costs.remark(), order.getFinishTime());
            }
        }
        for (DistRescueOrder order : rescueOrderService.list()) {
            if (RescueOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())
                && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                CostSnapshot costs = rescueCost(order);
                upsertRevenueDraft("road_rescue", "rescue_order", order.getId(), order.getOrderNo(), null, null,
                    yuanToCents(order.getTotalAmount()), costs.cents(), costs.remark(), order.getFinishTime());
            }
        }
        for (CarInsurancePolicy policy : insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .in(CarInsurancePolicy::getStatus, "effective", "expired"))) {
            if (!isInsurancePolicyRevenueEligible(policy)) {
                continue;
            }
            upsertInsuranceRevenueDraft(policy);
        }
        // 保单作废、购车取消或续保退款没有独立利润事件时，由补偿扫描撤销仍未确认的自动利润草稿；
        // 已确认利润不在这里静默改写，继续沿用财务人工冲正和审计流程。
        for (DistProfitItem item : profitItemMapper.selectList(new LambdaQueryWrapper<DistProfitItem>()
            .eq(DistProfitItem::getSourceType, "insurance_policy")
            .eq(DistProfitItem::getEntryMode, "auto")
            .eq(DistProfitItem::getItemStatus, "draft"))) {
            CarInsurancePolicy policy = item.getSourceId() == null ? null : insurancePolicyMapper.selectById(item.getSourceId());
            if (!isInsurancePolicyRevenueEligible(policy)) {
                reverseIndependentProfitDraft("insurance_policy", item.getSourceId());
            }
        }
    }

    /**
     * 事件消费者的定点入口。正常支付链路不得为了生成一笔利润草稿而扫描全部业务订单；
     * 扫描方法仅保留给历史数据补偿任务。
     */
    @Transactional(rollbackFor = Exception.class)
    public void syncIndependentProfitDraft(String sourceType, Long sourceId) {
        if (sourceType == null || sourceId == null) {
            return;
        }
        switch (sourceType) {
            case "accessory_order" -> {
                DistAccessoryOrder order = accessoryOrderService.getById(sourceId);
                if (order != null && order.getPaidAt() != null && order.getPayAmount() != null
                    && order.getPayAmount().compareTo(BigDecimal.ZERO) > 0
                    && !AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())) {
                    CostSnapshot costs = accessoryCost(order.getId());
                    upsertRevenueDraft("accessory", sourceType, order.getId(), order.getOrderNo(), null, null,
                        yuanToCents(order.getPayAmount()), costs.cents(), costs.remark(), order.getPaidAt());
                }
            }
            case "charging_order" -> {
                DistChargingOrder order = chargingOrderService.getById(sourceId);
                if (order != null && OrderStatus.COMPLETED.equals(order.getOrderStatus()) && order.getPayStatus() != null
                    && order.getPayStatus().getCode() == 1 && order.getTotalAmount() != null
                    && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                    CostSnapshot costs = chargingCost(order);
                    upsertRevenueDraft("charging", sourceType, order.getId(), order.getOrderNo(), null, null,
                        yuanToCents(order.getTotalAmount()), costs.cents(), costs.remark(), order.getPayTime());
                }
            }
            case "maintenance_order" -> {
                DistMaintenanceOrder order = maintenanceOrderService.getById(sourceId);
                if (order != null && MaintenanceOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())
                    && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                    CostSnapshot costs = maintenanceCost(order.getId());
                    upsertRevenueDraft("onsite_maintenance", sourceType, order.getId(), order.getOrderNo(),
                        null, null, yuanToCents(order.getTotalAmount()), costs.cents(), costs.remark(), order.getFinishTime());
                }
            }
            case "rescue_order" -> {
                DistRescueOrder order = rescueOrderService.getById(sourceId);
                if (order != null && RescueOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())
                    && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                    CostSnapshot costs = rescueCost(order);
                    upsertRevenueDraft("road_rescue", sourceType, order.getId(), order.getOrderNo(), null, null,
                        yuanToCents(order.getTotalAmount()), costs.cents(), costs.remark(), order.getFinishTime());
                }
            }
            case "insurance_policy" -> {
                CarInsurancePolicy policy = insurancePolicyMapper.selectById(sourceId);
                if (isInsurancePolicyRevenueEligible(policy)) {
                    upsertInsuranceRevenueDraft(policy);
                } else {
                    reverseIndependentProfitDraft(sourceType, sourceId);
                }
            }
            default -> throw new ServiceException("不支持的独立利润来源: " + sourceType);
        }
    }

    /** 保险利润独立于购车利润项：收入取客户保费，成本取保单冻结成本，不使用渠道返佣字段。 */
    private void upsertInsuranceRevenueDraft(CarInsurancePolicy policy) {
        if (policy == null || policy.getPremiumCents() == null || policy.getPremiumCents() <= 0) {
            return;
        }
        CarOrder order = policy.getOrderId() == null ? null : carOrderService.getById(policy.getOrderId());
        LocalDateTime occurred = policy.getPaidTime();
        if (occurred == null && order != null) {
            occurred = order.getFinalPaymentPaidTime();
        }
        upsertRevenueDraft("insurance", "insurance_policy", policy.getId(), policy.getPolicyNo(), null, null,
            policy.getPremiumCents(), policy.getCostCents(),
            "保险利润=客户保费-保险成本，不使用保险公司返佣或平台服务费", occurred);
    }

    private boolean isInsurancePolicyRevenueEligible(CarInsurancePolicy policy) {
        if (policy == null || !("effective".equals(policy.getStatus()) || "expired".equals(policy.getStatus()))
            || policy.getPremiumCents() == null || policy.getPremiumCents() <= 0 || policy.getOrderId() == null) {
            return false;
        }
        if (!("initial".equals(policy.getPolicyKind()) || "renewal".equals(policy.getPolicyKind()))) {
            // legacy 保单留给历史核对，不由新链路扫描任务自动生成利润项。
            return false;
        }
        CarOrder order = carOrderService.getById(policy.getOrderId());
        if (order == null || order.getCancelledTime() != null) {
            return false;
        }
        if ("1".equals(policy.getPayStatus())) {
            return true;
        }
        // 只有新链路标记为 initial 的初保继承购车尾款；migration 写入 legacy 的历史保单必须人工核对。
        return "initial".equals(policy.getPolicyKind()) && order.getFinalPaymentPaidTime() != null;
    }

    /** 退款事件仅自动撤销仍处于草稿的自动利润项，已确认利润必须走财务人工冲正并保留审计。 */
    @Transactional(rollbackFor = Exception.class)
    public void reverseIndependentProfitDraft(String sourceType, Long sourceId) {
        if (sourceType == null || sourceId == null) {
            return;
        }
        profitItemMapper.update(null, new LambdaUpdateWrapper<DistProfitItem>()
            .eq(DistProfitItem::getSourceType, sourceType)
            .eq(DistProfitItem::getSourceId, sourceId)
            .eq(DistProfitItem::getEntryMode, "auto")
            .eq(DistProfitItem::getItemStatus, "draft")
            .set(DistProfitItem::getItemStatus, STATUS_REVERSED)
            .set(DistProfitItem::getReversalReason, "支付退款")
            .set(DistProfitItem::getReversedBy, "finance-event")
            .set(DistProfitItem::getReversedTime, LocalDateTime.now()));
    }

    private void upsertRevenueDraft(String category, String sourceType, Long sourceId, String sourceNo,
                                    Long carOrderId, Long vehicleId, long revenueCents, Long costCents,
                                    String remark, LocalDateTime occurredTime) {
        String key = "auto:" + sourceType + ":" + sourceId + ":revenue";
        DistProfitItem existing = profitItemMapper.selectOne(new LambdaQueryWrapper<DistProfitItem>()
            .eq(DistProfitItem::getIdempotencyKey, key).last("LIMIT 1"));
        if (existing != null) {
            if ("draft".equals(existing.getItemStatus()) && "auto".equals(existing.getEntryMode())) {
                existing.setRevenueCents(revenueCents);
                existing.setCostCents(costCents);
                existing.setMarginBaseCents(revenueCents);
                existing.setRemark(remark);
                existing.setUpdateBy("finance-sync");
                profitItemMapper.updateById(existing);
            }
            linkIndependentSourceLedgers(sourceType, sourceId, existing.getId());
            return;
        }
        DistProfitItem item = new DistProfitItem();
        item.setIdempotencyKey(key);
        item.setCarOrderId(carOrderId);
        item.setVehicleId(vehicleId);
        item.setCategory(category);
        item.setSourceType(sourceType);
        item.setSourceId(sourceId);
        item.setSourceNo(sourceNo);
        item.setRevenueCents(revenueCents);
        item.setCostCents(costCents);
        item.setMarginBaseCents(revenueCents);
        item.setEntryMode("auto");
        item.setItemStatus("draft");
        item.setOccurredTime(occurredTime == null ? LocalDateTime.now() : occurredTime);
        item.setRemark(remark);
        item.setCreateBy("finance-sync");
        try {
            profitItemMapper.insert(item);
        } catch (DuplicateKeyException ignored) {
            // 补偿任务并发执行时由幂等键保证来源只导入一次。
        }
        DistProfitItem persisted = item.getId() == null ? profitItemMapper.selectOne(new LambdaQueryWrapper<DistProfitItem>()
            .eq(DistProfitItem::getIdempotencyKey, key).last("LIMIT 1")) : item;
        if (persisted != null) {
            linkIndependentSourceLedgers(sourceType, sourceId, persisted.getId());
        }
    }

    private CostSnapshot accessoryCost(Long orderId) {
        List<DistAccessoryOrderItem> items = accessoryOrderItemMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrderItem>()
            .eq(DistAccessoryOrderItem::getOrderId, orderId));
        long cents = 0L;
        boolean complete = !items.isEmpty();
        for (DistAccessoryOrderItem item : items) {
            if (item.getCost() == null || item.getQuantity() == null) {
                complete = false;
            } else {
                cents += yuanToCents(item.getCost().multiply(BigDecimal.valueOf(item.getQuantity())));
            }
        }
        return new CostSnapshot(complete ? cents : null,
            complete ? "已使用配件订单明细成本快照" : "配件明细存在未配置成本，需财务补录后确认");
    }

    private CostSnapshot maintenanceCost(Long orderId) {
        List<DistMaintenanceOrderItem> items = maintenanceOrderItemMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
            .eq(DistMaintenanceOrderItem::getOrderId, orderId));
        long cents = 0L;
        boolean complete = !items.isEmpty();
        for (DistMaintenanceOrderItem item : items) {
            if (item.getCost() == null || item.getQuantity() == null) {
                complete = false;
            } else {
                cents += yuanToCents(item.getCost().multiply(BigDecimal.valueOf(item.getQuantity())));
            }
        }
        return new CostSnapshot(complete ? cents : null,
            complete ? "已使用维保订单明细成本快照" : "维保明细存在未配置成本，需财务补录后确认");
    }

    private CostSnapshot chargingCost(DistChargingOrder order) {
        ChargingBillingMode electricityMode = order.getElectricityFeeBillingMode() == null
            ? order.getBillingMode() : order.getElectricityFeeBillingMode();
        ChargingBillingMode serviceMode = order.getServiceFeeBillingMode() == null
            ? order.getBillingMode() : order.getServiceFeeBillingMode();
        boolean complete = order.getElectricityCostRate() != null && order.getServiceCostRate() != null
            && order.getParkingCostRate() != null
            && chargingUsageComplete(electricityMode, order)
            && chargingUsageComplete(serviceMode, order)
            && order.getDurationMin() != null;
        BigDecimal electricity = calculateChargeCost(electricityMode, order.getElectricityCostRate(),
            order.getElectricityKwh(), order.getDurationMin());
        BigDecimal service = calculateChargeCost(serviceMode, order.getServiceCostRate(),
            order.getElectricityKwh(), order.getDurationMin());
        BigDecimal parking = defaultZero(order.getParkingCostRate()).multiply(
            BigDecimal.valueOf(Math.max(0, order.getDurationMin() == null ? 0 : order.getDurationMin())))
            .divide(BigDecimal.valueOf(60), 8, RoundingMode.HALF_UP);
        return new CostSnapshot(complete ? yuanToCents(electricity.add(service).add(parking)) : null,
            complete ? "已使用充电订单费率成本快照" : "充电订单缺少直接成本费率快照，需财务补录后确认");
    }

    private boolean chargingUsageComplete(ChargingBillingMode mode, DistChargingOrder order) {
        if (mode == ChargingBillingMode.HOUR) {
            return order.getDurationMin() != null;
        }
        return order.getElectricityKwh() != null;
    }

    private CostSnapshot rescueCost(DistRescueOrder order) {
        boolean complete = order.getCostAmount() != null && order.getUnitCostRate() != null;
        BigDecimal base = defaultZero(order.getCostAmount());
        BigDecimal distance = defaultZero(order.getUnitCostRate()).multiply(defaultZero(order.getDistance()));
        return new CostSnapshot(complete ? yuanToCents(base.add(distance)) : null,
            complete ? "已使用救援服务成本快照" : "救援服务未配置直接成本，需财务补录后确认");
    }

    private BigDecimal calculateChargeCost(ChargingBillingMode mode, BigDecimal rate,
                                           BigDecimal kwh, Integer durationMin) {
        BigDecimal base = mode == ChargingBillingMode.HOUR
            ? BigDecimal.valueOf(Math.max(0, durationMin == null ? 0 : durationMin))
                .divide(BigDecimal.valueOf(60), 8, RoundingMode.HALF_UP)
            : defaultZero(kwh);
        return defaultZero(rate).multiply(base).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private record CostSnapshot(Long cents, String remark) { }

    public IPage<IncomeAllocationVO> listAllocations(IncomeAllocationQueryDTO query) {
        accessPolicy.assertFinanceAccess();
        IncomeAllocationQueryDTO safe = query == null ? new IncomeAllocationQueryDTO() : query;
        LambdaQueryWrapper<DistIncomeAllocation> wrapper = new LambdaQueryWrapper<DistIncomeAllocation>()
            .ne(DistIncomeAllocation::getSettlementMode, "monthly")
            .eq(safe.getOrderId() != null, DistIncomeAllocation::getOrderId, safe.getOrderId())
            .eq(safe.getBeneficiaryUserId() != null, DistIncomeAllocation::getBeneficiaryUserId, safe.getBeneficiaryUserId())
            .eq(StringUtils.isNotEmpty(safe.getRoleLevel()), DistIncomeAllocation::getRoleLevel, safe.getRoleLevel())
            .eq(StringUtils.isNotEmpty(safe.getBenefitType()), DistIncomeAllocation::getBenefitType, safe.getBenefitType())
            .eq(StringUtils.isNotEmpty(safe.getAllocationStatus()), DistIncomeAllocation::getAllocationStatus, safe.getAllocationStatus())
            .eq(StringUtils.isNotEmpty(safe.getSettlementMode()), DistIncomeAllocation::getSettlementMode, safe.getSettlementMode())
            .eq(StringUtils.isNotEmpty(safe.getSourceType()) && !Boolean.TRUE.equals(safe.getUnclassifiedSource())
                    && !"car_order_commission".equals(safe.getSourceType()),
                DistIncomeAllocation::getSourceType, safe.getSourceType())
            .in("car_order_commission".equals(safe.getSourceType()) && !Boolean.TRUE.equals(safe.getUnclassifiedSource()),
                DistIncomeAllocation::getSourceType, "car_order_commission", "car_order")
            .and(Boolean.TRUE.equals(safe.getUnclassifiedSource()), q -> q.isNull(DistIncomeAllocation::getSourceType)
                .or().notIn(DistIncomeAllocation::getSourceType, "car_order_commission", "car_order"))
            .isNull("unbatched".equals(safe.getBatchState()), DistIncomeAllocation::getBatchId)
            .isNotNull("batched".equals(safe.getBatchState()), DistIncomeAllocation::getBatchId)
            .ge(safe.getBeginTime() != null, DistIncomeAllocation::getEligibleTime, safe.getBeginTime())
            .lt(safe.getEndTime() != null, DistIncomeAllocation::getEligibleTime, safe.getEndTime())
            .orderByDesc(DistIncomeAllocation::getEligibleTime).orderByDesc(DistIncomeAllocation::getId);
        IPage<DistIncomeAllocation> allocationPage = allocationMapper.selectPage(new Page<>(
            PageUtils.normalizePageNum(safe.getPageNum()), PageUtils.normalizePageSize(safe.getPageSize(), 20, 200)), wrapper);
        List<Long> pendingOrderIds = allocationPage.getRecords().stream()
            .filter(item -> STATUS_PENDING.equals(item.getAllocationStatus()))
            .map(DistIncomeAllocation::getOrderId).filter(Objects::nonNull).distinct().toList();
        List<CarOrder> pendingOrders = pendingOrderIds.isEmpty() ? List.of() : carOrderService.listByIds(pendingOrderIds);
        Map<Long, CarOrder> ordersById = pendingOrders == null ? Map.of() : pendingOrders.stream()
            .collect(Collectors.toMap(CarOrder::getId, Function.identity(), (left, right) -> left));
        return allocationPage.convert(item -> toAllocationListVO(item, ordersById.get(item.getOrderId())));
    }

    /**
     * 重新校验并安全推进一笔待生效归属。
     *
     * <p>资格不满足时原记录保持不变；满足时复用定时补偿中的来源校验、状态条件更新和幂等台账创建，
     * 不提供人工绕过签约、付款、交付或收益快照的强制生效入口。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public IncomeAllocationVO activatePendingAllocation(Long allocationId) {
        accessPolicy.assertFinanceAccess();
        DistIncomeAllocation allocation = allocationMapper.selectById(allocationId);
        if (allocation == null) {
            throw new ServiceException("收益归属记录不存在");
        }
        CarOrder order = allocation.getOrderId() == null ? null : carOrderService.getById(allocation.getOrderId());
        if (!STATUS_PENDING.equals(allocation.getAllocationStatus())) {
            return toAllocationListVO(allocation, order);
        }
        if (!pendingActivationBlockerCodes(allocation, order).isEmpty()) {
            return toAllocationListVO(allocation, order);
        }

        reconcileUnledgeredOrderAllocations(allocationId);
        DistIncomeAllocation refreshed = allocationMapper.selectById(allocationId);
        if (refreshed == null) {
            throw new ServiceException("收益归属记录已不存在");
        }
        CarOrder refreshedOrder = refreshed.getOrderId() == null ? null : carOrderService.getById(refreshed.getOrderId());
        IncomeAllocationVO result = toAllocationListVO(refreshed, refreshedOrder);
        if (STATUS_PENDING.equals(refreshed.getAllocationStatus())
            && (result.getActivationBlockerCodes() == null || result.getActivationBlockerCodes().isEmpty())) {
            // 资格已通过但记录未推进时提示需要核查，避免按钮继续显示为可立即生效。
            result.setActivationBlockerCodes(List.of("RECONCILIATION_DID_NOT_ADVANCE"));
            result.setCanActivateImmediately(false);
        }
        return result;
    }

    /** 财务收益归属看板统计：订单数按代理和订单去重，金额仅统计当前筛选集合。 */
    public Map<String, Long> allocationStatistics(IncomeAllocationQueryDTO query) {
        accessPolicy.assertFinanceAccess();
        IncomeAllocationQueryDTO safe = query == null ? new IncomeAllocationQueryDTO() : query;
        LambdaQueryWrapper<DistIncomeAllocation> wrapper = new LambdaQueryWrapper<DistIncomeAllocation>()
            // 已冲正收益不再参与看板金额和订单数统计；如需审计可通过状态筛选单独查询。
            .ne(StringUtils.isEmpty(safe.getAllocationStatus()), DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED)
            .eq(StringUtils.isNotEmpty(safe.getSourceType()), DistIncomeAllocation::getSourceType, safe.getSourceType())
            .eq(StringUtils.isNotEmpty(safe.getRoleLevel()), DistIncomeAllocation::getRoleLevel, safe.getRoleLevel())
            .eq(StringUtils.isNotEmpty(safe.getAllocationStatus()), DistIncomeAllocation::getAllocationStatus, safe.getAllocationStatus())
            .ge(safe.getBeginTime() != null, DistIncomeAllocation::getEligibleTime, safe.getBeginTime())
            .lt(safe.getEndTime() != null, DistIncomeAllocation::getEligibleTime, safe.getEndTime());
        List<DistIncomeAllocation> rows = allocationMapper.selectList(wrapper);
        long orders = rows.stream().map(row -> String.valueOf(row.getOrderId())).distinct().count();
        long amount = rows.stream().mapToLong(row -> safeLong(row.getAdjustedAmountCents())).sum();
        return Map.of("allocationCount", (long) rows.size(), "orderCount", orders, "amountCents", amount);
    }

    /** 为车辆销售及其他支持区域分红的业务创建待分红归属；该记录不会进入可提现现金台账。 */
    @Transactional(rollbackFor = Exception.class)
    public void upsertRegionalAllocation(String businessType, String sourceType, Long sourceId, String sourceNo,
                                         DistBusinessAttributionSnapshotServiceImpl.AttributionNode node, String beneficiaryName, long amountCents,
                                         LocalDateTime eligibleTime, String ruleVersion, String snapshotJson) {
        if (node == null || !Boolean.TRUE.equals(node.getEligible()) || node.getBeneficiaryUserId() == null || amountCents <= 0) return;
        String key = "regional:" + sourceType + ":" + sourceId + ":" + node.getBeneficiaryUserId() + ":" + node.getLevelKey();
        DistIncomeAllocation existing = allocationMapper.selectOne(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getIdempotencyKey, key).last("LIMIT 1"));
        if (existing != null) return;
        DistIncomeAllocation allocation = new DistIncomeAllocation();
        allocation.setIdempotencyKey(key);
        allocation.setOrderId(sourceId);
        allocation.setOrderNo(sourceNo);
        allocation.setSourceType(sourceType);
        allocation.setBeneficiaryUserId(node.getBeneficiaryUserId());
        allocation.setBeneficiaryName(beneficiaryName);
        allocation.setStoreId(node.getBeneficiaryStoreId());
        allocation.setRoleLevel(node.getLevelKey());
        allocation.setBenefitType("region_dividend");
        allocation.setDefaultAmountCents(amountCents);
        allocation.setAdjustedAmountCents(amountCents);
        // 车辆销售比例计佣等待交付，不在尾款阶段提前进入可结算池。
        allocation.setAllocationStatus("car_order_commission".equals(sourceType) ? STATUS_PENDING : STATUS_ELIGIBLE);
        allocation.setVisibilityScope("finance_only");
        allocation.setSettlementMode("monthly");
        allocation.setEligibleTime(eligibleTime == null ? LocalDateTime.now() : eligibleTime);
        allocation.setRuleVersion(ruleVersion == null ? "LEGACY-RATE" : ruleVersion);
        allocation.setAttributionSnapshotJson(snapshotJson);
        allocation.setCreateBy("finance-sync");
        try { allocationMapper.insert(allocation); } catch (DuplicateKeyException ignored) { }
    }

    public DividendBatchVO previewDividendBatch(LocalDate periodMonth) {
        accessPolicy.assertFinanceAccess();
        LocalDate month = normalizeClosedMonth(periodMonth);
        List<DistIncomeAllocation> allocations = loadMonthlyAllocations(month, null);
        DividendBatchVO preview = new DividendBatchVO();
        preview.setPeriodMonth(month);
        preview.setBatchStatus("preview");
        preview.setAllocationCount(allocations.size());
        List<DistDividendBatchItem> items = groupDividendItems(null, allocations);
        preview.setBeneficiaryCount(items.size());
        preview.setGrossAmountCents(items.stream().mapToLong(item -> safeLong(item.getGrossAmountCents())).sum());
        preview.setTaxAmountCents(0L);
        preview.setNetAmountCents(preview.getGrossAmountCents());
        preview.setItems(items.stream().map(this::toDividendItemVO).toList());
        return preview;
    }

    /** 旧按月创建入口停止新增，历史批次仍保留查询和结算。 */
    public Long createDividendBatch(DividendBatchCreateDTO dto) {
        accessPolicy.assertFinanceAccess();
        throw new ServiceException("请使用代理团队分红选单页面创建批次");
    }

    public IPage<DividendBatchVO> listDividendBatches(Integer pageNum, Integer pageSize) {
        accessPolicy.assertFinanceAccess();
        return dividendBatchMapper.selectPage(new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 20, 100)), new LambdaQueryWrapper<DistDividendBatch>()
            .orderByDesc(DistDividendBatch::getPeriodMonth)).convert(this::toDividendBatchVO);
    }

    public DividendBatchVO getDividendBatch(Long id) {
        accessPolicy.assertFinanceAccess();
        DistDividendBatch batch = dividendBatchMapper.selectById(id);
        if (batch == null) {
            throw new ServiceException("分红批次不存在");
        }
        DividendBatchVO vo = toDividendBatchVO(batch);
        Map<Long, List<IncomeAllocationVO>> allocationGroups = allocationMapper.selectList(
            new LambdaQueryWrapper<DistIncomeAllocation>().eq(DistIncomeAllocation::getBatchId, id)
                .orderByAsc(DistIncomeAllocation::getBatchItemId).orderByAsc(DistIncomeAllocation::getId))
            .stream().collect(Collectors.groupingBy(DistIncomeAllocation::getBatchItemId,
                LinkedHashMap::new, Collectors.mapping(this::toAllocationVO, Collectors.toList())));
        vo.setItems(dividendBatchItemMapper.selectList(new LambdaQueryWrapper<DistDividendBatchItem>()
            .eq(DistDividendBatchItem::getBatchId, id).orderByAsc(DistDividendBatchItem::getRoleLevel)
            .orderByAsc(DistDividendBatchItem::getBeneficiaryUserId)).stream().map(item -> {
                DividendBatchItemVO itemVO = toDividendItemVO(item);
                itemVO.setAllocations(allocationGroups.getOrDefault(item.getId(), List.of()));
                return itemVO;
            }).toList());
        return vo;
    }

    /** 草稿批次允许具有独立高风险权限的财务人员修正受益人本月税额。 */
    @Transactional(rollbackFor = Exception.class)
    public void adjustDividendBatchItemTax(Long itemId, DividendBatchItemTaxAdjustDTO dto) {
        accessPolicy.assertTaxAdjustmentAccess();
        DistDividendBatchItem item = dividendBatchItemMapper.selectById(itemId);
        if (item == null) {
            throw new ServiceException("月度分红汇总项不存在");
        }
        requireDraftDividendBatch(item.getBatchId());
        item.setTaxAdjustmentCents(dto.getTaxAdjustmentCents());
        item.setRemark(dto.getReason().trim());
        item.setUpdateBy(SecurityUtils.getUsername());
        dividendBatchItemMapper.updateById(item);
    }

    /** 异常订单在封账前从本批次排除，保留原归属及排除原因，不删除底层数据。 */
    @Transactional(rollbackFor = Exception.class)
    public void excludeDividendAllocation(Long allocationId, String reason) {
        accessPolicy.assertFinanceAccess();
        DistIncomeAllocation allocation = allocationMapper.selectById(allocationId);
        if (allocation == null || !STATUS_BATCHED.equals(allocation.getAllocationStatus())
            || !"monthly".equals(allocation.getSettlementMode()) || !"finance_only".equals(allocation.getVisibilityScope())) {
            throw new ServiceException("仅草稿批次中的区域分红归属允许排除");
        }
        requireDraftDividendBatch(allocation.getBatchId());
        allocation.setAllocationStatus(STATUS_REVERSED);
        allocation.setAdjustmentReason(reason.trim());
        allocation.setAdjustedBy(SecurityUtils.getUsername());
        allocation.setAdjustedTime(LocalDateTime.now());
        allocation.setUpdateBy(SecurityUtils.getUsername());
        allocationMapper.updateById(allocation);
        refreshDividendDraftTotals(allocation.getBatchId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void settleDividendBatch(Long id, String remark) {
        accessPolicy.assertFinanceAccess();
        DistDividendBatch batch = dividendBatchMapper.selectOne(new LambdaQueryWrapper<DistDividendBatch>()
            .eq(DistDividendBatch::getId, id).last("FOR UPDATE"));
        if (batch == null || !"draft".equals(batch.getBatchStatus())) {
            throw new ServiceException("分红批次不存在或已经封账");
        }
        if (batch.getBatchNo() != null && batch.getBatchNo().startsWith("TD")) {
            throw new ServiceException("请使用代理团队分红确认入口");
        }
        String operator = SecurityUtils.getUsername();
        // 分红批次属于高风险资金操作，制单人与复核/下发人必须分离，避免单人完成全流程。
        if (StringUtils.isNotEmpty(batch.getCreateBy()) && batch.getCreateBy().equals(operator)) {
            throw new ServiceException("分红批次必须由非制单人复核下发");
        }
        List<DistDividendBatchItem> items = dividendBatchItemMapper.selectList(
            new LambdaQueryWrapper<DistDividendBatchItem>().eq(DistDividendBatchItem::getBatchId, id).orderByAsc(DistDividendBatchItem::getId));
        long totalTax = 0L;
        long totalNet = 0L;
        long totalGross = 0L;
        int settledAllocationCount = 0;
        int settledBeneficiaryCount = 0;
        for (DistDividendBatchItem item : items) {
            List<DistIncomeAllocation> currentAllocations = allocationMapper.selectList(
                new LambdaQueryWrapper<DistIncomeAllocation>()
                    .eq(DistIncomeAllocation::getBatchItemId, item.getId())
                    .eq(DistIncomeAllocation::getAllocationStatus, STATUS_BATCHED));
            if (currentAllocations.isEmpty()) {
                item.setItemStatus("cancelled");
                item.setGrossAmountCents(0L);
                item.setNetAmountCents(0L);
                item.setUpdateBy(SecurityUtils.getUsername());
                dividendBatchItemMapper.updateById(item);
                continue;
            }
            item.setAllocationCount(currentAllocations.size());
            item.setGrossAmountCents(currentAllocations.stream()
                .mapToLong(row -> safeLong(row.getAdjustedAmountCents())).sum());
            TaxResult tax = calculateTax(item.getBeneficiaryUserId(), item.getRoleLevel(), "monthly_dividend",
                batch.getPeriodMonth(), item.getGrossAmountCents(), "dividend_batch_item", item.getId(),
                item.getTaxAdjustmentCents(), item.getRemark());
            DistFinanceLedger ledger = createNetLedger("monthly_dividend", "new_car", "monthly_agent_dividend",
                item.getId(), batch.getBatchNo(), item.getBeneficiaryUserId(), item.getBeneficiaryName(), null,
                tax.netAmountCents(), batch.getPeriodMonth().atStartOfDay(), tax.snapshotJson());
            item.setComputedTaxCents(tax.computedTaxCents());
            item.setFinalTaxCents(tax.finalTaxCents());
            item.setNetAmountCents(tax.netAmountCents());
            item.setTaxRuleSnapshotJson(tax.snapshotJson());
            item.setLedgerId(ledger.getId());
            item.setItemStatus("paid");
            item.setUpdateBy(operator);
            dividendBatchItemMapper.updateById(item);
            // 剔除订单后笔数可能变化，保存汇总项后再补来源证据，避免读取旧笔数误标来源缺失。
            moneySourceEnvironment.refreshUnknown(ledger);
            allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getBatchItemId, item.getId())
                .eq(DistIncomeAllocation::getAllocationStatus, STATUS_BATCHED)
                .set(DistIncomeAllocation::getAllocationStatus, STATUS_SETTLED)
                .set(DistIncomeAllocation::getLedgerId, ledger.getId()));
            totalTax += tax.finalTaxCents();
            totalNet += tax.netAmountCents();
            totalGross += item.getGrossAmountCents();
            settledAllocationCount += item.getAllocationCount();
            settledBeneficiaryCount++;
        }
        batch.setBatchStatus("paid");
        batch.setAllocationCount(settledAllocationCount);
        batch.setBeneficiaryCount(settledBeneficiaryCount);
        batch.setGrossAmountCents(totalGross);
        batch.setTaxAmountCents(totalTax);
        batch.setNetAmountCents(totalNet);
        batch.setSettledBy(operator);
        batch.setSettledTime(LocalDateTime.now());
        batch.setRemark(remark);
        batch.setUpdateBy(SecurityUtils.getUsername());
        dividendBatchMapper.updateById(batch);
    }

    public List<DistTaxRule> listTaxRules() {
        accessPolicy.assertFinanceAccess();
        return taxRuleMapper.selectList(new LambdaQueryWrapper<DistTaxRule>()
            .orderByAsc(DistTaxRule::getRoleLevel).orderByAsc(DistTaxRule::getIncomeType)
            .orderByDesc(DistTaxRule::getEffectiveFrom));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveTaxRule(TaxRuleSaveDTO dto) {
        accessPolicy.assertFinanceAccess();
        if (dto.getEffectiveTo() != null && !dto.getEffectiveTo().isAfter(dto.getEffectiveFrom())) {
            throw new ServiceException("税务规则失效时间必须晚于生效时间");
        }
        DistTaxRule rule = dto.getId() == null ? new DistTaxRule() : taxRuleMapper.selectById(dto.getId());
        if (rule == null) {
            throw new ServiceException("税务规则不存在");
        }
        BeanUtils.copyProperties(dto, rule);
        assertNoOverlappingEnabledTaxRule(rule);
        rule.setTaxRate(dto.getTaxRate().setScale(4, RoundingMode.HALF_UP));
        rule.setRuleVersion("TAX-" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        if (rule.getId() == null) {
            rule.setCreateBy(SecurityUtils.getUsername());
            taxRuleMapper.insert(rule);
        } else {
            rule.setUpdateBy(SecurityUtils.getUsername());
            taxRuleMapper.updateById(rule);
        }
        return rule.getId();
    }

    /** 兼容未带日期的旧调用方，默认查询本人全部已入账月度分红。 */
    public IPage<MonthlyDividendVO> listMyMonthlyDividends(Long userId, Integer pageNum, Integer pageSize) {
        return listMyMonthlyDividends(userId, pageNum, pageSize, null, null);
    }

    /** 代理角色端只读取已经封账的本人月度汇总，日期按批次实际入账时间筛选。 */
    public IPage<MonthlyDividendVO> listMyMonthlyDividends(Long userId, Integer pageNum, Integer pageSize,
                                                            LocalDate beginDate, LocalDate endDate) {
        AppDateRangeUtils.validate(beginDate, endDate);
        DistUser current = distUserMapper.selectById(userId);
        if (current == null || !Set.of(DistUserRoleType.PROVINCE_AGENT, DistUserRoleType.CITY_AGENT,
            DistUserRoleType.DISTRICT_AGENT).contains(current.getRoleType())) {
            throw new ServiceException("仅省、市、区县代理可查看月度分红");
        }
        Page<DistDividendBatchItem> pageRequest = new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 20, 100));
        IPage<DistDividendBatchItem> page = dividendBatchItemMapper.selectMyMonthlyDividendPage(pageRequest, userId,
            AppDateRangeUtils.beginTime(beginDate), AppDateRangeUtils.endTimeExclusive(endDate));
        List<Long> batchIds = page.getRecords().stream().map(DistDividendBatchItem::getBatchId).distinct().toList();
        Map<Long, DistDividendBatch> batches = batchIds.isEmpty() ? Map.of()
            : dividendBatchMapper.selectBatchIds(batchIds).stream()
                .collect(Collectors.toMap(DistDividendBatch::getId, Function.identity()));
        return page.convert(item -> {
            DistDividendBatch batch = batches.get(item.getBatchId());
            MonthlyDividendVO vo = new MonthlyDividendVO();
            vo.setId(item.getId());
            vo.setBatchNo(batch == null ? null : batch.getBatchNo());
            vo.setPeriodMonth(batch == null ? null : batch.getPeriodMonth());
            vo.setRoleLevel(item.getRoleLevel());
            vo.setOrderCount(item.getAllocationCount());
            vo.setGrossAmountCents(item.getGrossAmountCents());
            vo.setFinalTaxCents(item.getFinalTaxCents());
            vo.setNetAmountCents(item.getNetAmountCents());
            vo.setItemStatus(item.getItemStatus());
            vo.setSettledTime(batch == null ? null : batch.getSettledTime());
            return vo;
        });
    }

    /** 业务员、门店及其主管身份只读取本人逐单归属，区域代理必须走月度汇总接口。 */
    public IPage<IncomeAllocationVO> listMyOrderAllocations(Long userId, Integer pageNum, Integer pageSize) {
        DistUser current = distUserMapper.selectById(userId);
        if (current == null || !Set.of(DistUserRoleType.SALESMAN, DistUserRoleType.STORE).contains(current.getRoleType())) {
            throw new ServiceException("仅业务员和门店可查看本人逐单收益");
        }
        return allocationMapper.selectPage(new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 20, 100)), new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getBeneficiaryUserId, userId)
            .eq(DistIncomeAllocation::getSettlementMode, "order")
            .eq(DistIncomeAllocation::getVisibilityScope, "beneficiary_order")
            .in(DistIncomeAllocation::getRoleLevel, "salesman", "store", "manager")
            .orderByDesc(DistIncomeAllocation::getEligibleTime).orderByDesc(DistIncomeAllocation::getId))
            .convert(this::toAllocationVO);
    }

    /** 历史计佣模式预检与修复使用的固定金额归属读取入口。 */
    public List<DistIncomeAllocation> listOrderFixedAllocations(Long orderId) {
        if (orderId == null) return List.of();
        return allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getOrderId, orderId)
            .and(q -> q.isNull(DistIncomeAllocation::getSourceType)
                .or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
            .in(DistIncomeAllocation::getBenefitType,
                "salesman_direct", "store_direct", "store_assist", "store_fulfillment", "region_dividend", "store_milestone")
            .ne(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED));
    }

    public boolean hasFixedNewCarAllocation(Long orderId) {
        return orderId != null && allocationMapper.selectCount(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getOrderId, orderId)
            .and(q -> q.isNull(DistIncomeAllocation::getSourceType)
                .or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
            .in(DistIncomeAllocation::getBenefitType, "salesman_direct", "store_direct", "store_assist")) > 0;
    }

    /** 普通结算单确认时按入账月份累计核税并固化快照。 */
    @Transactional(rollbackFor = Exception.class)
    public TaxResult calculateSettlementTax(DistFinanceSettlement settlement, List<DistFinanceLedger> ledgers,
                                            Long taxAdjustmentCents, String adjustmentReason) {
        return calculateSettlementTax(settlement, ledgers, taxAdjustmentCents, adjustmentReason,
            SecurityUtils.getUsername());
    }

    /** 财务事件自动入账使用显式系统操作人，避免依赖不存在的 HTTP 登录上下文。 */
    @Transactional(rollbackFor = Exception.class)
    public TaxResult calculateSettlementTax(DistFinanceSettlement settlement, List<DistFinanceLedger> ledgers,
                                            Long taxAdjustmentCents, String adjustmentReason, String operator) {
        if (settlement == null || ledgers == null || ledgers.isEmpty()) {
            throw new ServiceException("结算核税缺少台账数据");
        }
        String roleLevel = resolveRoleLevel(settlement.getBeneficiaryUserId(), ledgers.get(0));
        return calculateTax(settlement.getBeneficiaryUserId(), roleLevel, settlement.getLedgerType(),
            LocalDate.now().withDayOfMonth(1), settlement.getTotalAmountCents(), "settlement", settlement.getId(),
            taxAdjustmentCents, adjustmentReason, operator);
    }

    /** 只计算普通结算参考税额，不写入税务评估；用于草稿逐笔核税页面。 */
    @Transactional(readOnly = true)
    public TaxResult previewSettlementTax(DistFinanceSettlement settlement, List<DistFinanceLedger> ledgers) {
        if (settlement == null || ledgers == null || ledgers.isEmpty()) {
            throw new ServiceException("结算核税缺少台账数据");
        }
        String roleLevel = resolveRoleLevel(settlement.getBeneficiaryUserId(), ledgers.get(0));
        return calculateTaxInternal(settlement.getBeneficiaryUserId(), roleLevel, settlement.getLedgerType(),
            LocalDate.now().withDayOfMonth(1), settlement.getTotalAmountCents(), "settlement", settlement.getId(),
            0L, null, false);
    }

    /**
     * 团队分红灵活批次使用独立的税务 assessment 来源键，避免与历史月度批次或普通结算单冲突。
     * 调用方应在同一事务中先清理仍处于草稿状态的旧 assessment，再调用本方法重算。
     */
    @Transactional(rollbackFor = Exception.class)
    public TaxResult calculateTeamDividendTax(Long beneficiaryId, String roleLevel, LocalDate taxMonth,
                                              Long itemId, long grossCents, Long taxAdjustmentCents,
                                              String adjustmentReason) {
        if (itemId == null || grossCents < 0) {
            throw new ServiceException("团队分红核税金额不合法");
        }
        return calculateTax(beneficiaryId, roleLevel, "monthly_dividend", taxMonth,
            grossCents, "team_dividend_batch_item", itemId, taxAdjustmentCents, adjustmentReason);
    }

    /** 草稿金额变化后删除旧税务快照，确保下一次计算不读取过期累计结果。 */
    @Transactional(rollbackFor = Exception.class)
    public void resetTeamDividendTaxAssessments(List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return;
        }
        taxAssessmentMapper.delete(new LambdaQueryWrapper<DistTaxAssessment>()
            .eq(DistTaxAssessment::getSourceType, "team_dividend_batch_item")
            .in(DistTaxAssessment::getSourceId, itemIds));
    }

    /**
     * 结算单入账后生成一条负向代扣税台账。税前收益台账和代扣税台账必须作为同一组进入提现，
     * 这样既保留税前佣金支出事实，也能保证用户最终只能提取 netAmountCents。
     */
    @Transactional(rollbackFor = Exception.class)
    public void markSettlementPaid(DistFinanceSettlement settlement, List<DistFinanceLedger> grossLedgers) {
        markSettlementPaid(settlement, grossLedgers, SecurityUtils.getUsername());
    }

    /** 自动入账与人工入账复用同一税款台账和收益归属迁移逻辑。 */
    @Transactional(rollbackFor = Exception.class)
    public void markSettlementPaid(DistFinanceSettlement settlement, List<DistFinanceLedger> grossLedgers,
                                   String operator) {
        if (settlement == null || grossLedgers == null || grossLedgers.isEmpty()) {
            throw new ServiceException("结算入账缺少收益台账");
        }
        long finalTax = safeLong(settlement.getFinalTaxCents());
        if (finalTax > 0) {
            DistFinanceLedger taxLedger = createNetLedger(settlement.getLedgerType(), "tax_withholding",
                "settlement_tax", settlement.getId(), settlement.getSettlementNo(), settlement.getBeneficiaryUserId(),
                settlement.getBeneficiaryName(), grossLedgers.get(0).getStoreId(), -finalTax, LocalDateTime.now(),
                settlement.getTaxRuleSnapshotJson(), STATUS_SETTLED);
            if (taxLedger.getSettlementId() == null) {
                taxLedger.setSettlementId(settlement.getId());
                taxLedger.setUpdateBy(operator);
                ledgerMapper.updateById(taxLedger);
            }
        }
        List<Long> ledgerIds = grossLedgers.stream().map(DistFinanceLedger::getId).toList();
        allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
            .in(DistIncomeAllocation::getLedgerId, ledgerIds)
            .eq(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
            .set(DistIncomeAllocation::getAllocationStatus, STATUS_SETTLED)
            .set(DistIncomeAllocation::getUpdateBy, operator));
    }

    /** 未入账结算单取消时移除其暂存核税记录，避免占用当月免征额；结算单自身仍保留税务快照供审计。 */
    @Transactional(rollbackFor = Exception.class)
    public void cancelSettlementTax(Long settlementId) {
        taxAssessmentMapper.delete(new LambdaQueryWrapper<DistTaxAssessment>()
            .eq(DistTaxAssessment::getSourceType, "settlement")
            .eq(DistTaxAssessment::getSourceId, settlementId));
    }

    /** 结算付款前由现金中心再次核对固定收益归属是否仍有效。 */
    public boolean isAllocationSourceEligible(Long allocationId) {
        DistIncomeAllocation allocation = allocationMapper.selectById(allocationId);
        if (allocation == null || STATUS_REVERSED.equals(allocation.getAllocationStatus())) return false;
        if (allocation.getBenefitType() != null && allocation.getBenefitType().endsWith("_recovery")) return true;
        return allocationSourceFacts(allocation).eligible();
    }

    /** 不同业务的主键空间互相独立，来源校验不得把服务订单当作购车订单读取。 */
    public SourceFacts allocationSourceFacts(DistIncomeAllocation allocation) {
        Long id = allocation.getOrderId();
        if (id == null) return new SourceFacts(false, 0L);
        String source = allocation.getSourceType();
        if (source == null || source.isBlank() || "car_order_commission".equals(source)) {
            CarOrder order = carOrderService.getById(id);
            return new SourceFacts(order != null && isCarOrderEligible(order), order == null ? 0L : safeLong(order.getTotalAmount()));
        }
        return switch (source) {
            case "accessory_order_commission" -> {
                DistAccessoryOrder o = accessoryOrderService.getById(id);
                yield new SourceFacts(o != null && o.getPaidAt() != null && o.getOrderStatus() != null
                    && !com.ruoyi.server.enums.AccessoryOrderStatus.WAIT_PAY.getCode().equals(o.getOrderStatus())
                    && !com.ruoyi.server.enums.AccessoryOrderStatus.CANCELED.getCode().equals(o.getOrderStatus())
                    && o.getPayAmount() != null && o.getPayAmount().signum() > 0,
                    o == null || o.getPayAmount() == null ? 0L : yuanToCents(o.getPayAmount()));
            }
            case "charging_order_commission" -> {
                DistChargingOrder o = chargingOrderService.getById(id);
                yield new SourceFacts(o != null && com.ruoyi.server.enums.OrderStatus.COMPLETED.equals(o.getOrderStatus())
                    && o.getPayStatus() != null && o.getPayStatus().getCode() == 1,
                    o == null || o.getTotalAmount() == null ? 0L : yuanToCents(o.getTotalAmount()));
            }
            case "maintenance_order_commission" -> {
                DistMaintenanceOrder o = maintenanceOrderService.getById(id);
                yield new SourceFacts(o != null && MaintenanceOrderStatus.COMPLETED.getCode().equals(o.getOrderStatus())
                    && "1".equals(o.getPayStatus()),
                    o == null || o.getTotalAmount() == null ? 0L : yuanToCents(o.getTotalAmount()));
            }
            case "rescue_order_commission" -> {
                DistRescueOrder o = rescueOrderService.getById(id);
                yield new SourceFacts(o != null && RescueOrderStatus.COMPLETED.getCode().equals(o.getOrderStatus())
                    && "1".equals(o.getPayStatus()),
                    o == null || o.getTotalAmount() == null ? 0L : yuanToCents(o.getTotalAmount()));
            }
            case "insurance_policy_commission" -> {
                CarInsurancePolicy policy = insurancePolicyMapper.selectById(id);
                boolean eligible = isInsurancePolicyRevenueEligible(policy);
                yield new SourceFacts(eligible, policy == null ? 0L : safeLong(policy.getPremiumCents()));
            }
            default -> new SourceFacts(false, 0L);
        };
    }

    public record SourceFacts(boolean eligible, long orderAmountCents) { }

    /** 订单取消后保留原已入账事实；未结算归属直接失效，已结算归属生成下一期负向追偿。 */
    @Transactional(rollbackFor = Exception.class)
    public void invalidateCarOrderAllocations(CarOrder order) {
        if (teamDividendRecoveryService != null) {
            teamDividendRecoveryService.onRefund("car_order_commission", order.getId(), "car_cancel:" + order.getId());
        }
        List<DistIncomeAllocation> allocations = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getOrderId, order.getId())
            .and(q -> q.isNull(DistIncomeAllocation::getSourceType).or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
            .ne(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED));
        Set<Long> affectedDraftBatchIds = new HashSet<>();
        for (DistIncomeAllocation allocation : allocations) {
            if (Set.of(STATUS_PENDING, STATUS_ELIGIBLE, STATUS_BATCHED).contains(allocation.getAllocationStatus())) {
                int reversed = allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                    .eq(DistIncomeAllocation::getId, allocation.getId())
                    .eq(DistIncomeAllocation::getAllocationStatus, allocation.getAllocationStatus())
                    .set(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED)
                    .set(DistIncomeAllocation::getRemark, "订单取消，结算前归属失效")
                    .set(DistIncomeAllocation::getUpdateBy, "finance-event"));
                if (reversed > 0 && STATUS_BATCHED.equals(allocation.getAllocationStatus()) && allocation.getBatchId() != null) {
                    affectedDraftBatchIds.add(allocation.getBatchId());
                }
                if (allocation.getLedgerId() != null) {
                    ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                        .eq(DistFinanceLedger::getId, allocation.getLedgerId())
                        // 结算草稿中的台账同样必须失效；否则取消结算单时会被释放为 available，
                        // 形成一个来源已取消却可反复编制结算单的资金陷阱。
                        .in(DistFinanceLedger::getLedgerStatus, "pending", "available", "settling")
                        .set(DistFinanceLedger::getLedgerStatus, STATUS_REVERSED)
                        .set(DistFinanceLedger::getReversalReason, "订单取消")
                        .set(DistFinanceLedger::getReversedBy, "finance-event")
                        .set(DistFinanceLedger::getReversedTime, LocalDateTime.now()));
                }
            } else if (STATUS_SETTLED.equals(allocation.getAllocationStatus())) {
                if (!"monthly".equals(allocation.getSettlementMode())
                    && !"store_milestone".equals(allocation.getBenefitType())) {
                    createRecoveryAllocation(order, allocation);
                }
            }
        }
        affectedDraftBatchIds.forEach(batchId -> refreshDividendDraftTotals(batchId, "finance-event"));
        if (order.getStoreId() != null) reconcileStoreMilestones(order.getStoreId());
    }

    private void createRecoveryAllocation(CarOrder order, DistIncomeAllocation original) {
        String key = "recovery:income_allocation:" + original.getId();
        if (allocationMapper.selectCount(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getIdempotencyKey, key)) > 0) {
            return;
        }
        DistIncomeAllocation recovery = new DistIncomeAllocation();
        recovery.setIdempotencyKey(key);
        recovery.setOrderId(order.getId());
        recovery.setOrderNo(order.getOrderNo());
        recovery.setBeneficiaryUserId(original.getBeneficiaryUserId());
        recovery.setBeneficiaryName(original.getBeneficiaryName());
        recovery.setStoreId(original.getStoreId());
        recovery.setRoleLevel(original.getRoleLevel());
        recovery.setBenefitType(original.getBenefitType() + "_recovery");
        recovery.setDefaultAmountCents(-safeLong(original.getAdjustedAmountCents()));
        recovery.setAdjustedAmountCents(-safeLong(original.getAdjustedAmountCents()));
        recovery.setAllocationStatus(STATUS_ELIGIBLE);
        recovery.setVisibilityScope(original.getVisibilityScope());
        recovery.setSettlementMode(original.getSettlementMode());
        recovery.setEligibleTime(LocalDateTime.now());
        recovery.setRuleVersion(original.getRuleVersion());
        recovery.setAttributionSnapshotJson(original.getAttributionSnapshotJson());
        recovery.setRemark("订单结算后取消，冲回原收益归属 " + original.getId());
        recovery.setCreateBy("finance-event");
        try {
            allocationMapper.insert(recovery);
            if ("order".equals(recovery.getSettlementMode())) {
                DistFinanceLedger ledger = createNetLedger("commission", order.getOrderType(), "income_allocation_recovery",
                    recovery.getId(), order.getOrderNo(), recovery.getBeneficiaryUserId(), recovery.getBeneficiaryName(),
                    recovery.getStoreId(), recovery.getAdjustedAmountCents(), LocalDateTime.now(),
                    recovery.getAttributionSnapshotJson(), "available");
                recovery.setLedgerId(ledger.getId());
                allocationMapper.updateById(recovery);
            }
        } catch (DuplicateKeyException ignored) {
            // 取消事件重放时唯一键保证每条原收益仅生成一次追偿。
        }
    }

    private TaxResult calculateTax(Long beneficiaryId, String roleLevel, String incomeType, LocalDate taxMonth,
                                   long grossCents, String sourceType, Long sourceId, Long adjustmentCents,
                                   String adjustmentReason) {
        return calculateTaxInternal(beneficiaryId, roleLevel, incomeType, taxMonth, grossCents, sourceType, sourceId,
            adjustmentCents, adjustmentReason, true);
    }

    private TaxResult calculateTax(Long beneficiaryId, String roleLevel, String incomeType, LocalDate taxMonth,
                                   long grossCents, String sourceType, Long sourceId, Long adjustmentCents,
                                   String adjustmentReason, String operator) {
        return calculateTaxInternal(beneficiaryId, roleLevel, incomeType, taxMonth, grossCents, sourceType, sourceId,
            adjustmentCents, adjustmentReason, true, operator);
    }

    private TaxResult calculateTaxInternal(Long beneficiaryId, String roleLevel, String incomeType, LocalDate taxMonth,
                                           long grossCents, String sourceType, Long sourceId, Long adjustmentCents,
                                           String adjustmentReason, boolean persist) {
        return calculateTaxInternal(beneficiaryId, roleLevel, incomeType, taxMonth, grossCents, sourceType, sourceId,
            adjustmentCents, adjustmentReason, persist,
            persist ? SecurityUtils.getUsername() : "finance-tax-preview");
    }

    private TaxResult calculateTaxInternal(Long beneficiaryId, String roleLevel, String incomeType, LocalDate taxMonth,
                                           long grossCents, String sourceType, Long sourceId, Long adjustmentCents,
                                           String adjustmentReason, boolean persist, String operator) {
        DistTaxAssessment existing = taxAssessmentMapper.selectOne(new LambdaQueryWrapper<DistTaxAssessment>()
            .eq(DistTaxAssessment::getSourceType, sourceType).eq(DistTaxAssessment::getSourceId, sourceId).last("LIMIT 1"));
        if (existing != null) {
            return new TaxResult(existing.getComputedTaxCents(), existing.getFinalTaxCents(),
                existing.getNetAmountCents(), existing.getRuleSnapshotJson());
        }
        // 正式核税会写入税务评估，因此锁定受益人主记录，让同一用户同月的两个结算事务
        // 串行计算累计免征额和已扣税额；预览只返回参考值，不落库，不应在只读事务中加行锁。
        LambdaQueryWrapper<DistUser> beneficiaryQuery = new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getId, beneficiaryId);
        if (persist) {
            beneficiaryQuery.last("FOR UPDATE");
        }
        DistUser beneficiary = distUserMapper.selectOne(beneficiaryQuery);
        if (beneficiary == null) {
            throw new ServiceException("核税受益人不存在");
        }
        DistTaxRule rule = findEffectiveTaxRule(roleLevel, incomeType, taxMonth.atStartOfDay());
        BigDecimal taxRate = rule == null ? BigDecimal.ZERO : rule.getTaxRate();
        long exemption = rule == null ? 0L : safeLong(rule.getExemptionCents());
        List<DistTaxAssessment> previous = taxAssessmentMapper.selectList(new LambdaQueryWrapper<DistTaxAssessment>()
            .eq(DistTaxAssessment::getBeneficiaryUserId, beneficiaryId)
            .eq(DistTaxAssessment::getTaxMonth, taxMonth.withDayOfMonth(1))
            .eq(DistTaxAssessment::getRoleLevel, roleLevel)
            .eq(DistTaxAssessment::getIncomeType, incomeType));
        long previousGross = previous.stream().mapToLong(item -> safeLong(item.getGrossAmountCents())).sum();
        long previousTax = previous.stream().mapToLong(item -> safeLong(item.getFinalTaxCents())).sum();
        long cumulativeGross = previousGross + grossCents;
        long cumulativeTax = BigDecimal.valueOf(Math.max(0L, cumulativeGross - exemption))
            .multiply(taxRate).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValue();
        long computed = Math.max(0L, cumulativeTax - previousTax);
        long adjustment = adjustmentCents == null ? 0L : adjustmentCents;
        long finalTax = Math.max(0L, Math.min(grossCents, computed + adjustment));
        long net = grossCents - finalTax;
        String snapshot = taxRuleSnapshot(rule, roleLevel, incomeType, exemption, taxRate);

        DistTaxAssessment assessment = new DistTaxAssessment();
        assessment.setBeneficiaryUserId(beneficiaryId);
        assessment.setTaxMonth(taxMonth.withDayOfMonth(1));
        assessment.setRoleLevel(roleLevel);
        assessment.setIncomeType(incomeType);
        assessment.setSourceType(sourceType);
        assessment.setSourceId(sourceId);
        assessment.setGrossAmountCents(grossCents);
        assessment.setCumulativeGrossCents(cumulativeGross);
        assessment.setComputedTaxCents(computed);
        assessment.setTaxAdjustmentCents(adjustment);
        assessment.setFinalTaxCents(finalTax);
        assessment.setNetAmountCents(net);
        assessment.setRuleVersion(rule == null ? "TAX-ZERO" : rule.getRuleVersion());
        assessment.setRuleSnapshotJson(snapshot);
        assessment.setAdjustmentReason(adjustment == 0L ? null : adjustmentReason);
        assessment.setCreateBy(operator);
        if (persist) {
            taxAssessmentMapper.insert(assessment);
        }
        return new TaxResult(computed, finalTax, net, snapshot);
    }

    private void upsertVehicleRevenueDraft(CarOrder order) {
        if (order.getTotalAmount() == null || order.getTotalAmount() <= 0 || order.getFinalPaymentPaidTime() == null) {
            return;
        }
        CarOrderInfo orderInfo = carOrderInfoMapper.selectById(order.getId());
        if (orderInfo == null) {
            // 没有订单费用快照时无法区分车辆、牌证及 GPS 等附属费用，留给财务补录，不能回退用订单总额把保险算回购车利润。
            return;
        }
        Long vehicleId = orderInfo == null ? null : orderInfo.getVehicleId();
        if (vehicleId == null) {
            CarVehicle vehicle = carVehicleMapper.selectOne(new LambdaQueryWrapper<CarVehicle>()
                .eq(CarVehicle::getLockedOrderId, order.getId()).last("LIMIT 1"));
            vehicleId = vehicle == null ? null : vehicle.getId();
        }

        LocalDateTime occurredTime = order.getFinalPaymentPaidTime();
        if (occurredTime == null) {
            return;
        }
        // 裸车价只作为车辆差价项收入；成本来自订单冻结快照，缺失时保持 null。
        long vehicleRevenue = safeLong(orderInfo.getCarPriceCents());
        insertCarOrderProfitDraft(order, vehicleId, "vehicle_margin", vehicleRevenue,
            orderInfo.getVehicleCostCents(), orderInfo.getOrderTaxCents(), 0L, 0L,
            order.getTotalAmount(), "车辆成交价或直接成本资料不完整时需财务补录后确认", occurredTime);
        insertCarOrderProfitDraft(order, vehicleId, "license", orderInfo.getConfirmedLicenseFeeCents(),
            orderInfo.getLicenseCostCents(), 0L, 0L, 0L, orderInfo.getConfirmedLicenseFeeCents(),
            "购车附属费用不参与分佣", occurredTime);
        insertCarOrderProfitDraft(order, vehicleId, "gps", orderInfo.getGpsFeeCents(),
            orderInfo.getGpsCostCents(), 0L, 0L, 0L, orderInfo.getGpsFeeCents(),
            "购车附属费用不参与分佣", occurredTime);
        insertCarOrderProfitDraft(order, vehicleId, "customer_service", orderInfo.getCustomerServiceFeeCents(),
            orderInfo.getCustomerServiceCostCents(), 0L, 0L, 0L, orderInfo.getCustomerServiceFeeCents(),
            "购车附属费用不参与分佣", occurredTime);
        // 保险保费已经在订单落地总额中，但保险利润由独立保单利润项按“保费-成本”核算，
        // 这里不再写入 insurance_rebate，避免把保单返佣和客户保费重复计入车辆利润。
        Long purchaseTax = orderInfo.getConfirmedPurchaseTaxCents();
        insertCarOrderProfitDraft(order, vehicleId, "purchase_tax", purchaseTax, purchaseTax,
            0L, 0L, purchaseTax, 0L, "购置税按代收代缴过路项记录", occurredTime);
    }

    private void insertCarOrderProfitDraft(CarOrder order, Long vehicleId, String category,
                                           Long revenueCents, Long costCents, Long businessTaxCents,
                                           Long commissionExpenseCents, Long passThroughCents,
                                           Long marginBaseCents, String remark, LocalDateTime occurredTime) {
        if (revenueCents == null) {
            return;
        }
        String key = "auto:car_order:" + category + ":" + order.getId();
        DistProfitItem existing = profitItemMapper.selectOne(new LambdaQueryWrapper<DistProfitItem>()
            .eq(DistProfitItem::getIdempotencyKey, key).last("LIMIT 1"));
        if (existing != null) {
            if ("draft".equals(existing.getItemStatus()) && "auto".equals(existing.getEntryMode())) {
                existing.setRevenueCents(revenueCents);
                existing.setCostCents(costCents);
                existing.setBusinessTaxCents(businessTaxCents);
                existing.setCommissionExpenseCents(commissionExpenseCents);
                existing.setPassThroughCents(passThroughCents);
                existing.setMarginBaseCents(marginBaseCents);
                existing.setRemark(remark);
                existing.setUpdateBy("finance-event");
                profitItemMapper.updateById(existing);
            }
            return;
        }
        DistProfitItem item = new DistProfitItem();
        item.setIdempotencyKey(key);
        item.setCarOrderId(order.getId());
        item.setVehicleId(vehicleId);
        item.setCategory(category);
        item.setSourceType("car_order");
        item.setSourceId(order.getId());
        item.setSourceNo(order.getOrderNo());
        item.setRevenueCents(revenueCents);
        item.setCostCents(costCents);
        item.setBusinessTaxCents(businessTaxCents);
        item.setCommissionExpenseCents(commissionExpenseCents);
        item.setPassThroughCents(passThroughCents);
        item.setMarginBaseCents(marginBaseCents);
        item.setEntryMode("auto");
        item.setItemStatus("draft");
        item.setOccurredTime(occurredTime);
        item.setRemark(remark);
        item.setCreateBy("finance-event");
        try {
            profitItemMapper.insert(item);
        } catch (DuplicateKeyException ignored) {
            // 同一订单事件并发消费时由幂等键保证同类利润草稿只生成一次。
        }
    }

    private DirectCommissionRecipient resolveDirectCommissionRecipient(Long orderId,
                                                                       DistBusinessAttributionSnapshot snapshot) {
        Long promoterUserId = snapshot.getDirectPromoterUserId();
        String promoterRole = snapshot.getDirectPromoterRoleSnapshot();
        if (promoterUserId == null || StringUtils.isEmpty(promoterRole)
            || !Set.of("store", "salesman").contains(promoterRole)) {
            return null;
        }
        if (referralRecordService == null) {
            throw new ServiceException("荐车记录服务不可用，无法确认固定佣金受益人");
        }
        DistReferralRecord referral = referralRecordService.getOne(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getOrderId, orderId)
            .eq(DistReferralRecord::getReferralType, "car")
            .last("LIMIT 1"), false);
        if (referral == null || !Objects.equals(referral.getReferrerId(), promoterUserId)) {
            throw new ServiceException("订单归属快照中的推荐人与荐车记录不一致，固定佣金待核查");
        }
        if (referral.getReferrerRoleSnapshot() != null
            && !Objects.equals(referral.getReferrerRoleSnapshot(), promoterRole)) {
            throw new ServiceException("荐车记录的推荐人身份与订单归属快照不一致，固定佣金待核查");
        }
        Long promoterStoreId = referral.getReferrerStoreId();
        if (promoterStoreId == null) {
            DistUser promoter = distUserMapper.selectById(promoterUserId);
            promoterStoreId = promoter == null ? null : promoter.getStoreId();
        }
        return new DirectCommissionRecipient(promoterUserId, promoterStoreId, promoterRole);
    }

    private void upsertAllocation(CarOrder order, DistBusinessAttributionSnapshotServiceImpl.AttributionNode node,
                                  String roleLevel, String benefitType, long amountCents, String visibility,
                                  String settlementMode, boolean eligible, String ruleVersion,
                                  DistBusinessAttributionSnapshot snapshot) {
        if (!isEligibleNode(node)) return;
        upsertAllocation(order, node.getBeneficiaryUserId(), node.getBeneficiaryStoreId(), roleLevel, benefitType,
            amountCents, visibility, settlementMode, eligible, ruleVersion, snapshot);
    }

    /** 直推奖励可以归给外部门店或业务员，受益人使用荐车记录冻结的推广人。 */
    private void upsertAllocation(CarOrder order, Long beneficiaryUserId, Long beneficiaryStoreId,
                                  String roleLevel, String benefitType, long amountCents, String visibility,
                                  String settlementMode, boolean eligible, String ruleVersion,
                                  DistBusinessAttributionSnapshot snapshot) {
        if (beneficiaryUserId == null || amountCents <= 0) return;
        // 保留已投入使用的新车幂等键前缀；订单主键全局唯一，二手车不会与新车收益冲突。
        String key = "fixed:new_car:" + order.getId() + ":" + benefitType + ":" + beneficiaryUserId;
        DistIncomeAllocation allocation = allocationMapper.selectOne(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getIdempotencyKey, key).last("LIMIT 1"));
        if (allocation == null && Set.of("store_direct", "salesman_direct").contains(benefitType)) {
            allocation = allocationMapper.selectOne(new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getOrderId, order.getId())
                .and(q -> q.isNull(DistIncomeAllocation::getSourceType)
                    .or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
                .eq(DistIncomeAllocation::getBenefitType, benefitType)
                .in(DistIncomeAllocation::getAllocationStatus, STATUS_PENDING, STATUS_ELIGIBLE)
                .isNull(DistIncomeAllocation::getLedgerId)
                .last("LIMIT 1"));
            if (allocation != null) {
                // 只有尚未入账的归属才能按订单冻结的荐车人更正；已生成台账的历史受益人不被静默改写。
                int reassigned = allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                    .eq(DistIncomeAllocation::getId, allocation.getId())
                    .in(DistIncomeAllocation::getAllocationStatus, STATUS_PENDING, STATUS_ELIGIBLE)
                    .isNull(DistIncomeAllocation::getLedgerId)
                    .set(DistIncomeAllocation::getIdempotencyKey, key)
                    .set(DistIncomeAllocation::getBeneficiaryUserId, beneficiaryUserId)
                    .set(DistIncomeAllocation::getBeneficiaryName, displayName(distUserMapper.selectById(beneficiaryUserId)))
                    .set(DistIncomeAllocation::getStoreId, beneficiaryStoreId)
                    .set(DistIncomeAllocation::getRoleLevel, roleLevel)
                    .set(DistIncomeAllocation::getRuleVersion, ruleVersion)
                    .set(DistIncomeAllocation::getUpdateBy, "finance-attribution"));
                if (reassigned == 1) {
                    allocation = allocationMapper.selectById(allocation.getId());
                } else {
                    log.warn("门店或业务员固定佣金归属已变化，保留原记录待核查，orderId={}, allocationId={}, beneficiaryUserId={}",
                        order.getId(), allocation.getId(), beneficiaryUserId);
                    return;
                }
            }
        }
        if (allocation != null) return;

        DistUser beneficiary = distUserMapper.selectById(beneficiaryUserId);
        DistIncomeAllocation created = new DistIncomeAllocation();
        created.setIdempotencyKey(key);
        created.setOrderId(order.getId());
        created.setOrderNo(order.getOrderNo());
        created.setSourceType("car_order_commission");
        created.setBeneficiaryUserId(beneficiaryUserId);
        created.setBeneficiaryName(displayName(beneficiary));
        created.setStoreId(beneficiaryStoreId);
        created.setRoleLevel(roleLevel);
        created.setBenefitType(benefitType);
        created.setDefaultAmountCents(amountCents);
        created.setAdjustedAmountCents(amountCents);
        // 固定佣金在交付前冻结；交车事件释放同一笔配置金额，不拆成推荐下单和交付两笔。
        created.setAllocationStatus(STATUS_PENDING);
        created.setVisibilityScope(visibility);
        created.setSettlementMode(settlementMode);
        created.setEligibleTime(eligible ? order.getDeliveredTime() : null);
        created.setRuleVersion(ruleVersion);
        Map<String, Object> attribution = new LinkedHashMap<>();
        attribution.put("snapshotId", snapshot.getId());
        attribution.put("snapshotRuleVersion", snapshot.getRuleVersion());
        attribution.put("directPromoterUserId", snapshot.getDirectPromoterUserId());
        attribution.put("directPromoterRole", snapshot.getDirectPromoterRoleSnapshot());
        attribution.put("benefitType", benefitType);
        created.setAttributionSnapshotJson(writeJson(attribution));
        created.setCreateBy("finance-event");
        try {
            allocationMapper.insert(created);
        } catch (DuplicateKeyException duplicate) {
            DistIncomeAllocation concurrent = allocationMapper.selectOne(new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getIdempotencyKey, key).last("LIMIT 1"));
            if (concurrent == null) throw duplicate;
        }
    }

    private record DirectCommissionRecipient(Long userId, Long storeId, String roleLevel) { }

    /** 订单满足签约、付款、交付及完成条件后释放佣金归属，并按幂等键创建现金台账。 */
    private void releaseCarOrderAllocations(Long orderId, Long profitItemId) {
        CarOrder order = carOrderService.getById(orderId);
        if (order == null || !isCarOrderEligible(order)) {
            return;
        }
        List<DistIncomeAllocation> allocations = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getOrderId, orderId)
            .and(q -> q.isNull(DistIncomeAllocation::getSourceType).or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
            .in(DistIncomeAllocation::getAllocationStatus, STATUS_PENDING, STATUS_ELIGIBLE)
            .isNull(DistIncomeAllocation::getProfitItemId));
        if (allocations == null || allocations.isEmpty()) return;
        for (DistIncomeAllocation allocation : allocations) {
            allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getId, allocation.getId())
                .in(DistIncomeAllocation::getAllocationStatus, STATUS_PENDING, STATUS_ELIGIBLE)
                .set(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
                .set(DistIncomeAllocation::getEligibleTime, order.getDeliveredTime() == null ? LocalDateTime.now() : order.getDeliveredTime())
                .set(DistIncomeAllocation::getProfitItemId, profitItemId)
                .set(DistIncomeAllocation::getUpdateBy,
                    profitItemId == null ? "delivery-event" : "profit-confirm"));
            if ("order".equals(allocation.getSettlementMode()) && allocation.getLedgerId() == null
                && allocation.getAdjustedAmountCents() != null && allocation.getAdjustedAmountCents() > 0) {
                DistFinanceLedger ledger = createNetLedger("commission", order.getOrderType(), "income_allocation", allocation.getId(),
                    order.getOrderNo(), allocation.getBeneficiaryUserId(), allocation.getBeneficiaryName(), allocation.getStoreId(),
                    allocation.getAdjustedAmountCents(), order.getDeliveredTime(), allocation.getAttributionSnapshotJson(), "available");
                allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                    .eq(DistIncomeAllocation::getId, allocation.getId()).isNull(DistIncomeAllocation::getLedgerId)
                    .set(DistIncomeAllocation::getLedgerId, ledger.getId()));
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, ledger.getId()).isNull(DistFinanceLedger::getProfitItemId)
                    .set(DistFinanceLedger::getProfitItemId, profitItemId));
            }
        }
        // 订单事件可以先于利润资料确认释放佣金；有利润项时才补做核算关联和门店里程碑。
        if (profitItemId == null) {
            return;
        }
        refreshConfirmedVehicleCommissionExpense(orderId, profitItemId);
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", orderId);
        if (snapshot == null) {
            return;
        }
        if (!"fixed".equals(snapshot.getCommissionMode())) {
            return;
        }
        FixedNewCarCommissionRuleDTO fixedRule = attributionSnapshotService.readFixedCommissionRule(snapshot);
        if (fixedRule == null) {
            return;
        }
        if (!Boolean.TRUE.equals(fixedRule.getFixedNewCarCommissionEnabled())) {
            return;
        }
        DistBusinessAttributionSnapshotServiceImpl.AttributionNode store = attributionSnapshotService.readNodes(snapshot).stream()
            .filter(node -> IDistBusinessAttributionSnapshotService.LEVEL_STORE.equals(node.getLevelKey()))
            .findFirst().orElse(null);
        if (isEligibleNode(store)) {
            ensureStoreMilestone(order, store, deliveryRuleConfigService.getConfig(), fixedRule.getRuleVersion(), snapshot, profitItemId);
            refreshConfirmedVehicleCommissionExpense(orderId, profitItemId);
        }
    }

    /** 交付后可能新建门店里程碑归属，确认利润时同步刷新佣金支出，避免净利润漏计该笔奖励。 */
    private void refreshConfirmedVehicleCommissionExpense(Long orderId, Long profitItemId) {
        List<DistIncomeAllocation> activeAllocations = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getOrderId, orderId)
                .and(q -> q.isNull(DistIncomeAllocation::getSourceType)
                    .or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
                .ne(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED));
        long commissionExpense = activeAllocations == null ? 0L
            : activeAllocations.stream().mapToLong(row -> safeLong(row.getAdjustedAmountCents())).sum();
        profitItemMapper.update(null, new LambdaUpdateWrapper<DistProfitItem>()
            .eq(DistProfitItem::getId, profitItemId)
            .eq(DistProfitItem::getItemStatus, "confirmed")
            .set(DistProfitItem::getCommissionExpenseCents, commissionExpense)
            .set(DistProfitItem::getUpdateBy, "profit-confirm"));
    }

    /** 将独立业务的已有佣金台账绑定到同来源利润项，保证利润、佣金和提现可追溯。 */
    private void linkIndependentSourceLedgers(String sourceType, Long sourceId, Long profitItemId) {
        if (sourceType == null || sourceId == null || profitItemId == null) {
            return;
        }
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSourceType, sourceType + "_commission")
            .eq(DistFinanceLedger::getSourceId, sourceId)
            .isNull(DistFinanceLedger::getProfitItemId)
            .set(DistFinanceLedger::getProfitItemId, profitItemId));
    }

    private void ensureStoreMilestone(CarOrder order, DistBusinessAttributionSnapshotServiceImpl.AttributionNode store,
                                      DeliveryRuleConfigDTO config, String ruleVersion,
                                      DistBusinessAttributionSnapshot snapshot, Long profitItemId) {
        Long storeId = store.getBeneficiaryStoreId();
        lockStoreForMilestone(storeId);
        reconcileStoreMilestonesLocked(storeId);
        int target = config.getStoreMilestoneOrderCount() == null ? 10 : config.getStoreMilestoneOrderCount();
        List<DistIncomeAllocation> activeMilestones = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getStoreId, storeId)
            .eq(DistIncomeAllocation::getBenefitType, "store_milestone")
            .in(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE, STATUS_BATCHED, STATUS_SETTLED));
        if (activeMilestones.stream().anyMatch(item -> milestoneTarget(item) == target)) return;
        List<DistIncomeAllocation> qualifyingRows = allocationMapper.selectList(
            new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getStoreId, storeId)
                .and(q -> q.isNull(DistIncomeAllocation::getSourceType)
                    .or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
                .in(DistIncomeAllocation::getBenefitType, "store_direct", "store_assist")
                .in(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE, STATUS_BATCHED, STATUS_SETTLED)
                .orderByAsc(DistIncomeAllocation::getEligibleTime)
                .orderByAsc(DistIncomeAllocation::getOrderId)
                .orderByAsc(DistIncomeAllocation::getId)
                .last("LIMIT " + target));
        if (qualifyingRows.size() < target) {
            return;
        }
        DistIncomeAllocation qualification = qualifyingRows.get(target - 1);
        String key = "milestone:store:" + storeId + ":" + target + ":" + qualification.getOrderId();
        DistUser beneficiary = distUserMapper.selectById(store.getBeneficiaryUserId());
        DistIncomeAllocation milestone = new DistIncomeAllocation();
        milestone.setIdempotencyKey(key);
        milestone.setOrderId(qualification.getOrderId());
        milestone.setOrderNo(qualification.getOrderNo());
        milestone.setBeneficiaryUserId(store.getBeneficiaryUserId());
        milestone.setBeneficiaryName(displayName(beneficiary));
        milestone.setStoreId(storeId);
        milestone.setRoleLevel("store");
        milestone.setBenefitType("store_milestone");
        long reward = valueOrDefault(config.getStoreMilestoneRewardCents(), 11000000L);
        milestone.setDefaultAmountCents(reward);
        milestone.setAdjustedAmountCents(reward);
        milestone.setAllocationStatus(STATUS_ELIGIBLE);
        milestone.setVisibilityScope("beneficiary_order");
        milestone.setSettlementMode("order");
        milestone.setEligibleTime(qualification.getEligibleTime());
        milestone.setRuleVersion(ruleVersion);
        milestone.setAttributionSnapshotJson(writeJson(Map.of("snapshotId", snapshot.getId(),
            "milestoneTarget", target, "milestoneRewardCents", reward,
            "qualificationOrderId", qualification.getOrderId(),
            "qualificationOrderIds", qualifyingRows.subList(0, target).stream()
                .map(DistIncomeAllocation::getOrderId).toList())));
        milestone.setProfitItemId(profitItemId);
        milestone.setCreateBy("finance-event");
        try {
            allocationMapper.insert(milestone);
            CarOrder qualificationOrder = carOrderService.getById(qualification.getOrderId());
            if (qualificationOrder == null) {
                throw new ServiceException("门店里程碑达标订单不存在，无法准确记录分红车型");
            }
            DistFinanceLedger ledger = createNetLedger("commission", qualificationOrder.getOrderType(), "income_allocation", milestone.getId(),
                qualification.getOrderNo(), milestone.getBeneficiaryUserId(), milestone.getBeneficiaryName(), milestone.getStoreId(),
                reward, qualification.getEligibleTime(), milestone.getAttributionSnapshotJson(), "available");
            milestone.setLedgerId(ledger.getId());
            allocationMapper.updateById(milestone);
            ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getId, ledger.getId()).isNull(DistFinanceLedger::getProfitItemId)
                .set(DistFinanceLedger::getProfitItemId, profitItemId));
        } catch (DuplicateKeyException ignored) {
            // 门店同一资格订单并发完成时，唯一键保证只生成一笔里程碑收益。
        }
    }

    /** 订单取消或退款后重新核算门店里程碑资格。调用方在当前事务内持有门店行锁。 */
    @Transactional(rollbackFor = Exception.class)
    public void reconcileStoreMilestones(Long storeId) {
        if (storeId == null) return;
        lockStoreForMilestone(storeId);
        reconcileStoreMilestonesLocked(storeId);
    }

    private void reconcileStoreMilestonesLocked(Long storeId) {
        if (storeId == null) return;
        List<DistIncomeAllocation> rows = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getStoreId, storeId)
            .eq(DistIncomeAllocation::getBenefitType, "store_milestone")
            .in(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE, STATUS_BATCHED, STATUS_SETTLED));
        for (DistIncomeAllocation milestone : rows) {
            int target = milestoneTarget(milestone);
            if (target < 1 || countQualifiedStoreOrders(storeId) >= target) continue;
            allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getId, milestone.getId())
                .in(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE, STATUS_BATCHED, STATUS_SETTLED)
                .set(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED)
                .set(DistIncomeAllocation::getRemark, "有效门店订单数低于里程碑门槛，收益资格已撤销")
                .set(DistIncomeAllocation::getUpdateBy, "milestone-reconcile"));
            DistFinanceLedger ledger = milestone.getLedgerId() == null ? null : ledgerMapper.selectById(milestone.getLedgerId());
            if (ledger == null) continue;
            if (Set.of(STATUS_SETTLED, "withdrawn", "withdrawing").contains(ledger.getLedgerStatus())) {
                if (commissionRecoveryService != null) {
                    commissionRecoveryService.onAllocationInvalidated(milestone.getId(),
                        "store_milestone_invalidated:" + milestone.getId(), "门店有效订单数低于里程碑门槛，待财务确认追偿");
                }
            } else if (Set.of("pending", "available", "settling").contains(ledger.getLedgerStatus())) {
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, ledger.getId())
                    .in(DistFinanceLedger::getLedgerStatus, "pending", "available", "settling")
                    .set(DistFinanceLedger::getLedgerStatus, STATUS_REVERSED)
                    .set(DistFinanceLedger::getReversalReason, "门店里程碑资格失效")
                    .set(DistFinanceLedger::getReversedBy, "milestone-reconcile")
                    .set(DistFinanceLedger::getReversedTime, LocalDateTime.now()));
            }
        }
        // 退款后在财务确认追偿前重新达标，恢复原已付款奖励并关闭待审债务，避免错误追回。
        int current = countQualifiedStoreOrders(storeId);
        if (commissionRecoveryService != null && current > 0) {
            List<DistIncomeAllocation> reversed = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getStoreId, storeId)
                .eq(DistIncomeAllocation::getBenefitType, "store_milestone")
                .eq(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED));
            for (DistIncomeAllocation milestone : reversed) {
                if (current >= milestoneTarget(milestone)) {
                    commissionRecoveryService.restorePendingAllocation(milestone.getId(),
                        "财务审核前门店有效订单数恢复达标，撤销待审追偿");
                }
            }
        }
    }

    private int countQualifiedStoreOrders(Long storeId) {
        List<DistIncomeAllocation> rows = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getStoreId, storeId)
            .and(q -> q.isNull(DistIncomeAllocation::getSourceType)
                .or().eq(DistIncomeAllocation::getSourceType, "car_order_commission"))
            .in(DistIncomeAllocation::getBenefitType, "store_direct", "store_assist")
            .in(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE, STATUS_BATCHED, STATUS_SETTLED));
        Set<Long> qualified = new HashSet<>();
        for (DistIncomeAllocation row : rows) {
            if (row.getOrderId() != null && isAllocationSourceEligible(row.getId())) qualified.add(row.getOrderId());
        }
        return qualified.size();
    }

    private int milestoneTarget(DistIncomeAllocation allocation) {
        try {
            return objectMapper.readTree(allocation.getAttributionSnapshotJson())
                .path("milestoneTarget").asInt(0);
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void lockStoreForMilestone(Long storeId) {
        if (jdbcTemplate == null || storeId == null) return;
        jdbcTemplate.queryForList("SELECT id FROM dist_store WHERE id=? FOR UPDATE", storeId);
    }

    private DistDividendBatch requireDraftDividendBatch(Long batchId) {
        if (batchId == null) {
            throw new ServiceException("收益归属尚未进入月度分红批次");
        }
        DistDividendBatch batch = dividendBatchMapper.selectOne(new LambdaQueryWrapper<DistDividendBatch>()
            .eq(DistDividendBatch::getId, batchId).last("FOR UPDATE"));
        if (batch == null || !"draft".equals(batch.getBatchStatus())) {
            throw new ServiceException("仅待复核的月度分红批次允许调整");
        }
        if (batch.getBatchNo() != null && batch.getBatchNo().startsWith("TD")) {
            throw new ServiceException("灵活批次请在团队分红页面取消后重新选单，不能通过旧入口修改");
        }
        return batch;
    }

    /** 草稿批次底层金额变化后同步受益人汇总和批次合计，避免页面与封账口径不一致。 */
    private void refreshDividendDraftTotals(Long batchId) {
        refreshDividendDraftTotals(batchId, SecurityUtils.getUsername());
    }

    /** 订单事件也会触发草稿重算，因此操作者由调用方明确传入，不能依赖当前 HTTP 登录上下文。 */
    private void refreshDividendDraftTotals(Long batchId, String operator) {
        DistDividendBatch batch = requireDraftDividendBatch(batchId);
        List<DistIncomeAllocation> active = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getBatchId, batchId)
            .eq(DistIncomeAllocation::getAllocationStatus, STATUS_BATCHED));
        Map<Long, List<DistIncomeAllocation>> byItem = active.stream().collect(
            Collectors.groupingBy(DistIncomeAllocation::getBatchItemId));
        List<DistDividendBatchItem> items = dividendBatchItemMapper.selectList(
            new LambdaQueryWrapper<DistDividendBatchItem>().eq(DistDividendBatchItem::getBatchId, batchId));
        long batchGross = 0L;
        int beneficiaryCount = 0;
        for (DistDividendBatchItem item : items) {
            List<DistIncomeAllocation> rows = byItem.getOrDefault(item.getId(), List.of());
            long gross = rows.stream().mapToLong(row -> safeLong(row.getAdjustedAmountCents())).sum();
            item.setAllocationCount(rows.size());
            item.setGrossAmountCents(gross);
            item.setComputedTaxCents(0L);
            item.setFinalTaxCents(0L);
            item.setNetAmountCents(gross);
            item.setItemStatus(rows.isEmpty() ? "cancelled" : "draft");
            item.setUpdateBy(operator);
            dividendBatchItemMapper.updateById(item);
            if (!rows.isEmpty()) {
                batchGross += gross;
                beneficiaryCount++;
            }
        }
        batch.setAllocationCount(active.size());
        batch.setBeneficiaryCount(beneficiaryCount);
        batch.setGrossAmountCents(batchGross);
        batch.setTaxAmountCents(0L);
        batch.setNetAmountCents(batchGross);
        batch.setUpdateBy(operator);
        dividendBatchMapper.updateById(batch);
    }

    private List<DistIncomeAllocation> loadMonthlyAllocations(LocalDate month, Long batchId) {
        return loadMonthlyAllocations(month, batchId, null);
    }

    private List<DistIncomeAllocation> loadMonthlyAllocations(LocalDate month, Long batchId, List<Long> allocationIds) {
        LocalDateTime start = month.atStartOfDay();
        LocalDateTime end = month.plusMonths(1).atStartOfDay();
        return allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getSettlementMode, "monthly")
            .eq(DistIncomeAllocation::getVisibilityScope, "finance_only")
            .eq(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
            .isNull(batchId == null, DistIncomeAllocation::getBatchId)
            .eq(batchId != null, DistIncomeAllocation::getBatchId, batchId)
            .in(allocationIds != null && !allocationIds.isEmpty(), DistIncomeAllocation::getId, allocationIds)
            .ge(DistIncomeAllocation::getEligibleTime, start).lt(DistIncomeAllocation::getEligibleTime, end)
            .orderByAsc(DistIncomeAllocation::getBeneficiaryUserId).orderByAsc(DistIncomeAllocation::getRoleLevel));
    }

    private List<DistDividendBatchItem> groupDividendItems(Long batchId, List<DistIncomeAllocation> allocations) {
        Map<String, List<DistIncomeAllocation>> groups = allocations.stream().collect(Collectors.groupingBy(
            item -> dividendKey(item.getBeneficiaryUserId(), item.getRoleLevel()), LinkedHashMap::new, Collectors.toList()));
        List<DistDividendBatchItem> result = new ArrayList<>();
        for (List<DistIncomeAllocation> group : groups.values()) {
            DistIncomeAllocation first = group.get(0);
            DistDividendBatchItem item = new DistDividendBatchItem();
            item.setBatchId(batchId);
            item.setBeneficiaryUserId(first.getBeneficiaryUserId());
            item.setBeneficiaryName(first.getBeneficiaryName());
            item.setRoleLevel(first.getRoleLevel());
            item.setAllocationCount(group.size());
            item.setGrossAmountCents(group.stream().mapToLong(row -> safeLong(row.getAdjustedAmountCents())).sum());
            item.setComputedTaxCents(0L);
            item.setTaxAdjustmentCents(0L);
            item.setFinalTaxCents(0L);
            item.setNetAmountCents(item.getGrossAmountCents());
            item.setItemStatus("draft");
            result.add(item);
        }
        return result;
    }

    private DistFinanceLedger createNetLedger(String ledgerType, String businessType, String sourceType, Long sourceId,
                                               String sourceNo, Long beneficiaryId, String beneficiaryName, Long storeId,
                                               long amountCents, LocalDateTime occurredTime, String snapshotJson) {
        return createNetLedger(ledgerType, businessType, sourceType, sourceId, sourceNo, beneficiaryId,
            beneficiaryName, storeId, amountCents, occurredTime, snapshotJson, STATUS_SETTLED);
    }

    private DistFinanceLedger createNetLedger(String ledgerType, String businessType, String sourceType, Long sourceId,
                                               String sourceNo, Long beneficiaryId, String beneficiaryName, Long storeId,
                                               long amountCents, LocalDateTime occurredTime, String snapshotJson,
                                               String ledgerStatus) {
        String idempotency = ledgerType + ":" + sourceType + ":" + sourceId + ":" + beneficiaryId;
        DistFinanceLedger existing = ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getIdempotencyKey, idempotency).last("LIMIT 1"));
        if (existing != null) {
            moneySourceEnvironment.refreshUnknown(existing);
            return existing;
        }
        DistFinanceLedger ledger = new DistFinanceLedger();
        ledger.setLedgerNo("FL" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        ledger.setIdempotencyKey(idempotency);
        ledger.setLedgerType(ledgerType);
        ledger.setBusinessType(businessType);
        ledger.setSourceType(sourceType);
        ledger.setSourceId(sourceId);
        moneySourceEnvironment.stampNew(ledger);
        ledger.setSourceNo(sourceNo);
        ledger.setBeneficiaryUserId(beneficiaryId);
        ledger.setBeneficiaryName(beneficiaryName);
        ledger.setStoreId(storeId);
        ledger.setAmountCents(amountCents);
        ledger.setLedgerStatus(ledgerStatus);
        ledger.setOccurredTime(occurredTime == null ? LocalDateTime.now() : occurredTime);
        ledger.setAvailableTime(STATUS_SETTLED.equals(ledgerStatus) ? LocalDateTime.now() : occurredTime);
        ledger.setSnapshotJson(snapshotJson);
        ledger.setCreateBy("finance-compliance");
        try {
            ledgerMapper.insert(ledger);
            return ledger;
        } catch (DuplicateKeyException duplicate) {
            DistFinanceLedger concurrent = ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getIdempotencyKey, idempotency).last("LIMIT 1"));
            if (concurrent != null) {
                return concurrent;
            }
            throw duplicate;
        }
    }

    private DistTaxRule findEffectiveTaxRule(String roleLevel, String incomeType, LocalDateTime at) {
        List<DistTaxRule> rules = taxRuleMapper.selectList(new LambdaQueryWrapper<DistTaxRule>()
            .eq(DistTaxRule::getEnabled, true)
            .in(DistTaxRule::getRoleLevel, roleLevel, "all")
            .in(DistTaxRule::getIncomeType, incomeType, "all")
            .le(DistTaxRule::getEffectiveFrom, at)
            .and(q -> q.isNull(DistTaxRule::getEffectiveTo).or().gt(DistTaxRule::getEffectiveTo, at))
            .orderByDesc(DistTaxRule::getEffectiveFrom));
        return rules.stream().max(Comparator
            .comparingInt((DistTaxRule rule) -> (roleLevel.equals(rule.getRoleLevel()) ? 2 : 0)
                + (incomeType.equals(rule.getIncomeType()) ? 1 : 0))
            .thenComparing(DistTaxRule::getEffectiveFrom)
            .thenComparing(DistTaxRule::getId, Comparator.nullsLast(Comparator.naturalOrder())))
            .orElse(null);
    }

    /**
     * 相同角色层级和收益类型的启用规则必须是互不重叠的半开区间 [effectiveFrom, effectiveTo)。
     * "all" 是独立的回退范围，不与具体角色或具体收益类型互斥，由查询时的特异性排序决定优先级。
     */
    private void assertNoOverlappingEnabledTaxRule(DistTaxRule candidate) {
        if (!Boolean.TRUE.equals(candidate.getEnabled())) {
            return;
        }
        List<DistTaxRule> sameScopeRules = taxRuleMapper.selectList(new LambdaQueryWrapper<DistTaxRule>()
            .eq(DistTaxRule::getRoleLevel, candidate.getRoleLevel())
            .eq(DistTaxRule::getIncomeType, candidate.getIncomeType())
            .eq(DistTaxRule::getEnabled, true)
            .ne(candidate.getId() != null, DistTaxRule::getId, candidate.getId())
            // 依赖 idx_tax_rule_match 锁定同一逻辑范围，防止并发保存跨过应用层区间校验。
            .last("FOR UPDATE"));
        boolean overlaps = sameScopeRules.stream().anyMatch(existing -> overlaps(
            candidate.getEffectiveFrom(), candidate.getEffectiveTo(),
            existing.getEffectiveFrom(), existing.getEffectiveTo()));
        if (overlaps) {
            throw new ServiceException("同一角色层级和收益类型的启用税务规则生效区间不能重叠");
        }
    }

    private boolean overlaps(LocalDateTime leftFrom, LocalDateTime leftTo,
                             LocalDateTime rightFrom, LocalDateTime rightTo) {
        return (leftTo == null || rightFrom.isBefore(leftTo))
            && (rightTo == null || leftFrom.isBefore(rightTo));
    }

    private String resolveRoleLevel(Long beneficiaryId, DistFinanceLedger ledger) {
        if (ledger != null && "income_allocation".equals(ledger.getSourceType())) {
            DistIncomeAllocation allocation = allocationMapper.selectById(ledger.getSourceId());
            if (allocation != null) {
                return allocation.getRoleLevel();
            }
        }
        DistUser user = distUserMapper.selectById(beneficiaryId);
        if (user == null || user.getLevel() == null) {
            return "unknown";
        }
        return switch (user.getLevel()) {
            case SALESMAN -> "salesman";
            case STORE -> "store";
            case DISTRICT_AGENT -> "district";
            case CITY_AGENT -> "city";
            case PROVINCE_AGENT -> "province";
            default -> "other";
        };
    }

    private String taxRuleSnapshot(DistTaxRule rule, String roleLevel, String incomeType, long exemption,
                                   BigDecimal taxRate) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("ruleVersion", rule == null ? "TAX-ZERO" : rule.getRuleVersion());
        snapshot.put("roleLevel", roleLevel);
        snapshot.put("incomeType", incomeType);
        snapshot.put("taxRate", taxRate);
        snapshot.put("exemptionCents", exemption);
        return writeJson(snapshot);
    }

    private LocalDate normalizeClosedMonth(LocalDate periodMonth) {
        if (periodMonth == null) {
            throw new ServiceException("分红月份不能为空");
        }
        LocalDate month = periodMonth.withDayOfMonth(1);
        if (!month.isBefore(LocalDate.now().withDayOfMonth(1))) {
            throw new ServiceException("只能封账已经结束的自然月");
        }
        return month;
    }

    private boolean hasFrozenUsedCarCommissionRule(DistBusinessAttributionSnapshot snapshot) {
        if (snapshot == null) return false;
        String mode = snapshot.getCommissionMode();
        if (!"fixed".equals(mode) && !"percentage".equals(mode)) return false;
        return attributionSnapshotService.readFixedCommissionRule(snapshot) != null;
    }
    private boolean isCarOrderEligible(CarOrder order) {
        return order.getFinalPaymentPaidTime() != null && order.getDeliveredTime() != null
            && order.getContractSignedTime() != null && order.getCancelledTime() == null
            && !Boolean.FALSE.equals(order.getCommissionEligible())
            && CarOrderStatus.COMPLETED.equals(order.getOrderStatus());
    }

    private boolean isEligibleNode(DistBusinessAttributionSnapshotServiceImpl.AttributionNode node) {
        return node != null && Boolean.TRUE.equals(node.getEligible()) && node.getBeneficiaryUserId() != null;
    }

    /** 兼容旧快照中主管节点因缺少来源门店被标成不可分佣、但原管理奖仍允许的历史口径。 */
    private boolean isManagerAllocationEligible(DistBusinessAttributionSnapshotServiceImpl.AttributionNode node) {
        return node != null && node.getBeneficiaryUserId() != null
            && (Boolean.TRUE.equals(node.getEligible()) || "source_store_missing".equals(node.getIneligibleReason()));
    }

    /** 旧百分比订单缺少固定金额快照时，仅从原订金管理奖流水读取金额，不使用当前后台值。 */
    private Long legacyManagerRewardCents(Long orderId, Long managerUserId) {
        if (jdbcTemplate == null || orderId == null || managerUserId == null) return null;
        List<Long> amounts = jdbcTemplate.query("SELECT amount_cents FROM dist_referral_income_detail "
                + "WHERE order_id=? AND user_id=? AND income_type='manager_bonus' "
                + "AND income_status IN ('pending','available','settled') ORDER BY id LIMIT 1",
            (rs, rowNum) -> rs.getLong(1), orderId, managerUserId);
        return amounts.isEmpty() ? null : amounts.get(0);
    }

    private String fixedRuleVersion(DeliveryRuleConfigDTO config) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("enabledFrom", config.getFixedNewCarCommissionEnabledFrom());
        rule.put("salesman", config.getSalesmanDirectRewardCents());
        rule.put("storeDirect", config.getStoreDirectRewardCents());
        rule.put("storeAssist", config.getStoreAssistRewardCents());
        rule.put("province", config.getProvinceCarDividendCents());
        rule.put("city", config.getCityCarDividendCents());
        rule.put("district", config.getDistrictCarDividendCents());
        rule.put("manager", config.getManagerRewardCents());
        rule.put("milestoneCount", config.getStoreMilestoneOrderCount());
        rule.put("milestoneReward", config.getStoreMilestoneRewardCents());
        return "FIXED-" + Integer.toUnsignedString(writeJson(rule).hashCode(), 16).toUpperCase();
    }

    private void copyProfitFields(ProfitItemSaveDTO dto, DistProfitItem item) {
        item.setCarOrderId(dto.getCarOrderId());
        item.setVehicleId(dto.getVehicleId());
        item.setCategory(dto.getCategory());
        item.setSourceType(dto.getSourceType());
        item.setSourceId(dto.getSourceId());
        item.setSourceNo(dto.getSourceNo());
        item.setRevenueCents(dto.getRevenueCents());
        item.setCostCents(dto.getCostCents());
        item.setBusinessTaxCents(dto.getBusinessTaxCents());
        item.setCommissionExpenseCents(dto.getCommissionExpenseCents());
        item.setPassThroughCents(dto.getPassThroughCents());
        item.setMarginBaseCents(dto.getMarginBaseCents());
        item.setOccurredTime(dto.getOccurredTime());
        item.setRemark(dto.getRemark());
    }

    private void validateProfitCategory(String category) {
        if (!PROFIT_CATEGORIES.contains(category)) {
            throw new ServiceException("不支持的利润分类");
        }
    }

    private ProfitItemVO toProfitItemVO(DistProfitItem item) {
        ProfitItemVO vo = new ProfitItemVO();
        BeanUtils.copyTo(item, vo);
        if (item.getRevenueCents() == null || item.getCostCents() == null) {
            return vo;
        }
        long gross = item.getRevenueCents() - item.getCostCents();
        vo.setProfitCents(gross);
        vo.setNetProfitCents(gross - safeLong(item.getBusinessTaxCents())
            - safeLong(item.getCommissionExpenseCents()));
        return vo;
    }

    /**
     * 佣金与利润项通过订单事实建立只写一次的追溯关系。该动作不改变原有收益台账的状态，
     * 因此不会影响已经进入结算或提现流程的资金，只补齐财务审计链路。
     */
    private void linkCarOrderAllocations(Long orderId, Long profitItemId) {
        List<DistIncomeAllocation> allocations = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getOrderId, orderId)
            .isNull(DistIncomeAllocation::getProfitItemId));
        for (DistIncomeAllocation allocation : allocations) {
            allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getId, allocation.getId())
                .isNull(DistIncomeAllocation::getProfitItemId)
                .set(DistIncomeAllocation::getProfitItemId, profitItemId));
            if (allocation.getLedgerId() != null) {
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, allocation.getLedgerId())
                    .isNull(DistFinanceLedger::getProfitItemId)
                    .set(DistFinanceLedger::getProfitItemId, profitItemId));
            }
        }
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .in(DistFinanceLedger::getSourceType, "car_order_commission", "car_order_service_fee")
            .eq(DistFinanceLedger::getSourceId, orderId)
            .isNull(DistFinanceLedger::getProfitItemId)
            .set(DistFinanceLedger::getProfitItemId, profitItemId));
    }

    private IncomeAllocationVO toAllocationVO(DistIncomeAllocation item) {
        IncomeAllocationVO vo = new IncomeAllocationVO();
        BeanUtils.copyTo(item, vo);
        return vo;
    }

    private IncomeAllocationVO toAllocationListVO(DistIncomeAllocation item, CarOrder order) {
        IncomeAllocationVO vo = toAllocationVO(item);
        List<String> blockers = STATUS_PENDING.equals(item.getAllocationStatus())
            ? pendingActivationBlockerCodes(item, order) : List.of();
        vo.setActivationBlockerCodes(blockers);
        vo.setCanActivateImmediately(STATUS_PENDING.equals(item.getAllocationStatus()) && blockers.isEmpty());
        return vo;
    }

    /** 返回稳定的阻塞原因编码；业务文案由管理端维护，避免服务端混入展示层文本。 */
    private List<String> pendingActivationBlockerCodes(DistIncomeAllocation allocation, CarOrder order) {
        List<String> blockers = new ArrayList<>();
        String sourceType = allocation.getSourceType();
        if (sourceType != null && !sourceType.isBlank()
            && !Set.of("car_order_commission", "car_order").contains(sourceType)) {
            blockers.add("UNSUPPORTED_SOURCE_TYPE");
        }
        if (!"order".equals(allocation.getSettlementMode())) blockers.add("UNSUPPORTED_SETTLEMENT_MODE");
        if (!"beneficiary_order".equals(allocation.getVisibilityScope())) blockers.add("UNSUPPORTED_VISIBILITY_SCOPE");
        if (allocation.getRoleLevel() == null || !Set.of("salesman", "store", "manager").contains(allocation.getRoleLevel())) {
            blockers.add("UNSUPPORTED_BENEFICIARY_LEVEL");
        }
        if (allocation.getLedgerId() != null) blockers.add("LEDGER_ALREADY_LINKED");
        if (allocation.getBatchId() != null || allocation.getBatchItemId() != null) blockers.add("BATCH_ALREADY_LINKED");
        if (allocation.getAdjustedAmountCents() == null || allocation.getAdjustedAmountCents() <= 0L) {
            blockers.add("INVALID_AMOUNT");
        }
        if (StringUtils.isEmpty(allocation.getAttributionSnapshotJson())) blockers.add("ATTRIBUTION_SNAPSHOT_MISSING");
        if (allocation.getOrderId() == null) blockers.add("ORDER_ID_MISSING");
        if (order == null) {
            if (allocation.getOrderId() != null) blockers.add("ORDER_NOT_FOUND");
            return blockers;
        }

        boolean cancelled = order.getCancelledTime() != null || CarOrderStatus.CANCELED.equals(order.getOrderStatus());
        if (cancelled) {
            blockers.add("ORDER_CANCELLED");
        } else if (!CarOrderStatus.COMPLETED.equals(order.getOrderStatus())) {
            blockers.add("ORDER_NOT_COMPLETED");
        }
        if (order.getContractSignedTime() == null) blockers.add("CONTRACT_NOT_SIGNED");
        if (order.getFinalPaymentPaidTime() == null) blockers.add("FINAL_PAYMENT_NOT_PAID");
        if (order.getDeliveredTime() == null) blockers.add("VEHICLE_NOT_DELIVERED");
        if (Boolean.FALSE.equals(order.getCommissionEligible())) blockers.add("COMMISSION_DISABLED");
        return blockers;
    }

    private DividendBatchVO toDividendBatchVO(DistDividendBatch item) {
        DividendBatchVO vo = new DividendBatchVO();
        BeanUtils.copyTo(item, vo);
        return vo;
    }

    private DividendBatchItemVO toDividendItemVO(DistDividendBatchItem item) {
        DividendBatchItemVO vo = new DividendBatchItemVO();
        BeanUtils.copyTo(item, vo);
        return vo;
    }

    private long sum(List<DistProfitItem> items, Function<DistProfitItem, Long> extractor) {
        return items.stream().map(extractor).mapToLong(this::safeLong).sum();
    }

    private BigDecimal rate(long profit, long base) {
        return base <= 0 ? BigDecimal.ZERO : BigDecimal.valueOf(profit).multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(base), 4, RoundingMode.HALF_UP);
    }

    private long safeLong(Long value) {
        return value == null ? 0L : value;
    }

    private long yuanToCents(BigDecimal yuan) {
        return yuan == null ? 0L : yuan.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private long valueOrDefault(Long value, long defaultValue) {
        return value == null ? defaultValue : value;
    }

    private String displayName(DistUser user) {
        if (user == null) {
            return null;
        }
        return StringUtils.isNotEmpty(user.getRealName()) ? user.getRealName() : user.getUsername();
    }

    private String dividendKey(Long userId, String roleLevel) {
        return userId + ":" + roleLevel;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("财务规则快照序列化失败");
        }
    }

    public record TaxResult(long computedTaxCents, long finalTaxCents, long netAmountCents, String snapshotJson) {
    }
}
