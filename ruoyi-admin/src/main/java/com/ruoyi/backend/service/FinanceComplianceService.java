package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.backend.entity.domain.DistDividendBatch;
import com.ruoyi.backend.entity.domain.DistDividendBatchItem;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceSettlement;
import com.ruoyi.backend.entity.domain.DistIncomeAllocation;
import com.ruoyi.backend.entity.domain.DistIncomeAllocationAdjustment;
import com.ruoyi.backend.entity.domain.DistProfitItem;
import com.ruoyi.backend.entity.domain.DistTaxAssessment;
import com.ruoyi.backend.entity.domain.DistTaxRule;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.backend.entity.dto.FixedNewCarCommissionRuleDTO;
import com.ruoyi.backend.entity.dto.DividendBatchCreateDTO;
import com.ruoyi.backend.entity.dto.DividendBatchItemTaxAdjustDTO;
import com.ruoyi.backend.entity.dto.IncomeAllocationAdjustDTO;
import com.ruoyi.backend.entity.dto.IncomeAllocationQueryDTO;
import com.ruoyi.backend.entity.dto.ProfitItemQueryDTO;
import com.ruoyi.backend.entity.dto.ProfitItemSaveDTO;
import com.ruoyi.backend.entity.dto.TaxRuleSaveDTO;
import com.ruoyi.backend.entity.vo.DividendBatchItemVO;
import com.ruoyi.backend.entity.vo.DividendBatchVO;
import com.ruoyi.backend.entity.vo.IncomeAllocationVO;
import com.ruoyi.backend.entity.vo.MonthlyDividendVO;
import com.ruoyi.backend.entity.vo.ProfitItemVO;
import com.ruoyi.backend.entity.vo.VehicleProfitVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.AccessoryOrderStatus;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarVehicleMapper;
import com.ruoyi.backend.mapper.DistDividendBatchItemMapper;
import com.ruoyi.backend.mapper.DistDividendBatchMapper;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistIncomeAllocationMapper;
import com.ruoyi.backend.mapper.DistIncomeAllocationAdjustmentMapper;
import com.ruoyi.backend.mapper.DistProfitItemMapper;
import com.ruoyi.backend.mapper.DistTaxAssessmentMapper;
import com.ruoyi.backend.mapper.DistTaxRuleMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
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
        "vehicle_margin", "insurance_rebate", "finance_rebate", "license", "decoration",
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
    private final DistIncomeAllocationAdjustmentMapper allocationAdjustmentMapper;
    private final DistDividendBatchMapper dividendBatchMapper;
    private final DistDividendBatchItemMapper dividendBatchItemMapper;
    private final DistTaxRuleMapper taxRuleMapper;
    private final DistTaxAssessmentMapper taxAssessmentMapper;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistUserMapper distUserMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarVehicleMapper carVehicleMapper;
    private final ICarOrderService carOrderService;
    private final DistAccessoryOrderService accessoryOrderService;
    private final IDistChargingOrderService chargingOrderService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final DistBusinessAttributionSnapshotService attributionSnapshotService;
    private final ObjectMapper objectMapper;

    public IPage<ProfitItemVO> listProfitItems(ProfitItemQueryDTO query) {
        accessPolicy.assertFinanceAccess();
        ProfitItemQueryDTO safe = query == null ? new ProfitItemQueryDTO() : query;
        LambdaQueryWrapper<DistProfitItem> wrapper = new LambdaQueryWrapper<DistProfitItem>()
            .eq(safe.getCarOrderId() != null, DistProfitItem::getCarOrderId, safe.getCarOrderId())
            .eq(safe.getVehicleId() != null, DistProfitItem::getVehicleId, safe.getVehicleId())
            .eq(StringUtils.isNotEmpty(safe.getCategory()), DistProfitItem::getCategory, safe.getCategory())
            .eq(StringUtils.isNotEmpty(safe.getItemStatus()), DistProfitItem::getItemStatus, safe.getItemStatus())
            .ge(safe.getBeginTime() != null, DistProfitItem::getOccurredTime, safe.getBeginTime())
            .le(safe.getEndTime() != null, DistProfitItem::getOccurredTime, safe.getEndTime())
            .orderByDesc(DistProfitItem::getOccurredTime)
            .orderByDesc(DistProfitItem::getId);
        return profitItemMapper.selectPage(new Page<>(PageUtils.normalizePageNum(safe.getPageNum()),
            PageUtils.normalizePageSize(safe.getPageSize(), 20, 200)), wrapper).convert(this::toProfitItemVO);
    }

    public VehicleProfitVO getVehicleProfit(Long orderId) {
        accessPolicy.assertFinanceAccess();
        if (orderId == null) {
            throw new ServiceException("购车订单ID不能为空");
        }
        List<DistProfitItem> items = profitItemMapper.selectList(new LambdaQueryWrapper<DistProfitItem>()
            .eq(DistProfitItem::getCarOrderId, orderId)
            .ne(DistProfitItem::getItemStatus, STATUS_REVERSED)
            .orderByAsc(DistProfitItem::getOccurredTime).orderByAsc(DistProfitItem::getId));
        long revenue = sum(items, DistProfitItem::getRevenueCents);
        long cost = sum(items, DistProfitItem::getCostCents);
        long marginBase = sum(items, DistProfitItem::getMarginBaseCents);
        long payout = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getOrderId, orderId)
                .ne(DistIncomeAllocation::getAllocationStatus, STATUS_REVERSED))
            .stream().mapToLong(item -> safeLong(item.getAdjustedAmountCents())).sum();
        long gross = revenue - cost;
        long net = gross - payout;
        Long vehicleId = items.stream().map(DistProfitItem::getVehicleId).filter(Objects::nonNull).findFirst().orElse(null);
        boolean complete = !items.isEmpty() && items.stream().allMatch(item -> "confirmed".equals(item.getItemStatus()));
        return VehicleProfitVO.builder()
            .carOrderId(orderId).vehicleId(vehicleId).revenueCents(revenue).costCents(cost)
            .grossProfitCents(gross).payoutExpenseCents(payout).netProfitCents(net)
            .marginBaseCents(marginBase).grossMarginRate(rate(gross, marginBase)).netMarginRate(rate(net, marginBase))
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
        String operator = SecurityUtils.getUsername();
        int updated = profitItemMapper.update(null, new LambdaUpdateWrapper<DistProfitItem>()
            .eq(DistProfitItem::getId, id).eq(DistProfitItem::getItemStatus, "draft")
            .set(DistProfitItem::getItemStatus, "confirmed")
            .set(DistProfitItem::getConfirmedBy, operator)
            .set(DistProfitItem::getConfirmedTime, LocalDateTime.now())
            .set(DistProfitItem::getRemark, reason)
            .set(DistProfitItem::getUpdateBy, operator));
        if (updated != 1) {
            throw new ServiceException("利润项不存在或当前状态不能确认");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void reverseProfitItem(Long id, String reason) {
        accessPolicy.assertFinanceAccess();
        String operator = SecurityUtils.getUsername();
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
    }

    /** 购车资金或交付事件触发时，幂等刷新固定收益归属和车辆收入草稿。 */
    @Transactional(rollbackFor = Exception.class)
    public void syncCarOrder(Long orderId) {
        CarOrder order = carOrderService.getById(orderId);
        if (order == null || !"new_car".equals(order.getOrderType())) {
            return;
        }
        if (order.getCancelledTime() != null || CarOrderStatus.CANCELED.equals(order.getOrderStatus())
            || Boolean.FALSE.equals(order.getCommissionEligible())) {
            invalidateCarOrderAllocations(order);
            return;
        }
        upsertVehicleRevenueDraft(order);
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", orderId);
        if (snapshot == null) {
            return;
        }
        // 新订单必须读取创建时冻结的金额与开关。只有字段上线前的存量订单会在首次同步时补齐一次，
        // 之后同样不再读取当前配置，从而保证规则变更只影响新订单。
        FixedNewCarCommissionRuleDTO fixedRule = attributionSnapshotService.ensureFixedCommissionRule(snapshot);
        if (!Boolean.TRUE.equals(fixedRule.getFixedNewCarCommissionEnabled())) {
            return;
        }
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        Map<String, DistBusinessAttributionSnapshotService.AttributionNode> nodes = attributionSnapshotService
            .readNodes(snapshot).stream().collect(Collectors.toMap(
                DistBusinessAttributionSnapshotService.AttributionNode::getLevelKey, Function.identity(), (left, right) -> left));
        boolean eligible = isCarOrderEligible(order);
        String ruleVersion = fixedRule.getRuleVersion();
        DistBusinessAttributionSnapshotService.AttributionNode salesman = nodes.get(DistBusinessAttributionSnapshotService.LEVEL_SALESMAN);
        DistBusinessAttributionSnapshotService.AttributionNode store = nodes.get(DistBusinessAttributionSnapshotService.LEVEL_STORE);
        boolean agentDirect = DistBusinessAttributionSnapshotService.MODE_AGENT_DIRECT.equals(snapshot.getAttributionMode());
        boolean hasSalesman = isEligibleNode(salesman);
        if (agentDirect) {
            // 代理直推订单使用冻结的代理个人奖；履约门店只取得履约收益，不计入门店直推。
            upsertAllocation(order, store, "store", "store_fulfillment",
                fixedRule.getStoreAssistRewardCents(), "beneficiary_order", "order", eligible, ruleVersion, snapshot);
        } else if (hasSalesman) {
            upsertAllocation(order, salesman, "salesman", "salesman_direct",
                fixedRule.getSalesmanDirectRewardCents(), "beneficiary_order", "order", eligible, ruleVersion, snapshot);
            upsertAllocation(order, store, "store", "store_assist",
                fixedRule.getStoreAssistRewardCents(), "beneficiary_order", "order", eligible, ruleVersion, snapshot);
        } else {
            upsertAllocation(order, store, "store", "store_direct",
                fixedRule.getStoreDirectRewardCents(), "beneficiary_order", "order", eligible, ruleVersion, snapshot);
        }
        upsertAllocation(order, nodes.get(DistBusinessAttributionSnapshotService.LEVEL_PROVINCE), "province",
            "region_dividend", fixedRule.getProvinceCarDividendCents(), "finance_only", "monthly", eligible, ruleVersion, snapshot);
        upsertAllocation(order, nodes.get(DistBusinessAttributionSnapshotService.LEVEL_CITY), "city",
            "region_dividend", fixedRule.getCityCarDividendCents(), "finance_only", "monthly", eligible, ruleVersion, snapshot);
        upsertAllocation(order, nodes.get(DistBusinessAttributionSnapshotService.LEVEL_DISTRICT), "district",
            "region_dividend", fixedRule.getDistrictCarDividendCents(), "finance_only", "monthly", eligible, ruleVersion, snapshot);

        DistBusinessAttributionSnapshotService.AttributionNode manager = nodes.get(DistBusinessAttributionSnapshotService.LEVEL_MANAGER_SCOPE);
        // 门店自营订单没有业务员，不产生主管管理奖；主管本人以业务员身份成交时也只保留业务员直推奖。
        if (!agentDirect && hasSalesman && isEligibleNode(manager)
            && !Objects.equals(manager.getBeneficiaryUserId(), salesman.getBeneficiaryUserId())) {
            upsertAllocation(order, manager, "manager", "manager", fixedRule.getManagerRewardCents(),
                "beneficiary_order", "order", eligible, ruleVersion, snapshot);
        }
        if (eligible && isEligibleNode(store)) {
            ensureStoreMilestone(order, store, config, ruleVersion, snapshot);
        }
    }

    /**
     * 补偿已生效但尚未关联现金台账的逐单收益归属。
     *
     * <p>正常流程由订单事件调用 {@link #syncCarOrder(Long)} 完成。本方法只处理已经存在的
     * {@code eligible} 归属，直接使用归属表中冻结的金额和快照创建台账，不重新读取当前分佣规则，
     * 以修复历史事件丢失或消费延迟造成的“有收益归属、无现金台账”数据缺口。</p>
     *
     * @return 本次成功关联台账的收益归属条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int reconcileUnledgeredOrderAllocations() {
        List<DistIncomeAllocation> candidates = allocationMapper.selectList(
            new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getSettlementMode, "order")
                .eq(DistIncomeAllocation::getVisibilityScope, "beneficiary_order")
                .in(DistIncomeAllocation::getRoleLevel, "salesman", "store", "manager")
                .eq(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
                .isNull(DistIncomeAllocation::getLedgerId)
                .gt(DistIncomeAllocation::getAdjustedAmountCents, 0L)
                .last("LIMIT 200"));
        if (candidates == null || candidates.isEmpty()) {
            return 0;
        }

        int repaired = 0;
        for (DistIncomeAllocation allocation : candidates) {
            // 查询条件负责缩小扫描范围，这里的再次校验用于应对并发更新或历史脏数据，
            // 避免已关联、已冲正、非正向金额被补偿为新的现金台账。
            if (!STATUS_ELIGIBLE.equals(allocation.getAllocationStatus())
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

            DistFinanceLedger ledger = createNetLedger("commission", "new_car", "income_allocation",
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

    /**
     * 将现有订单中能够直接证明的实收金额导入利润草稿。采购、渠道和履约成本统一留空为0并标记资料不完整，
     * 不根据门店、人员关系或分佣金额反推成本；无法明确关联车辆的订单保留为独立业务利润。
     */
    @Transactional(rollbackFor = Exception.class)
    public void syncIndependentProfitDrafts() {
        for (DistAccessoryOrder order : accessoryOrderService.list()) {
            if (order.getPaidAt() != null && order.getPayAmount() != null
                && order.getPayAmount().compareTo(BigDecimal.ZERO) > 0
                && !AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())) {
                upsertRevenueDraft("accessory", "accessory_order", order.getId(), order.getOrderNo(), null, null,
                    yuanToCents(order.getPayAmount()), order.getPaidAt());
            }
        }
        for (DistChargingOrder order : chargingOrderService.list()) {
            if (OrderStatus.COMPLETED.equals(order.getOrderStatus()) && order.getPayStatus() != null
                && order.getPayStatus().getCode() == 1 && order.getTotalAmount() != null
                && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                upsertRevenueDraft("charging", "charging_order", order.getId(), order.getOrderNo(), null, null,
                    yuanToCents(order.getTotalAmount()), order.getPayTime());
            }
        }
        for (DistMaintenanceOrder order : maintenanceOrderService.list()) {
            if ("3".equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())
                && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                upsertRevenueDraft("onsite_maintenance", "maintenance_order", order.getId(), order.getOrderNo(),
                    order.getCarOrderId(), order.getVehicleId(), yuanToCents(order.getTotalAmount()), order.getFinishTime());
            }
        }
        for (DistRescueOrder order : rescueOrderService.list()) {
            if ("3".equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())
                && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                upsertRevenueDraft("road_rescue", "rescue_order", order.getId(), order.getOrderNo(), null, null,
                    yuanToCents(order.getTotalAmount()), order.getFinishTime());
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
                    upsertRevenueDraft("accessory", sourceType, order.getId(), order.getOrderNo(), null, null,
                        yuanToCents(order.getPayAmount()), order.getPaidAt());
                }
            }
            case "charging_order" -> {
                DistChargingOrder order = chargingOrderService.getById(sourceId);
                if (order != null && OrderStatus.COMPLETED.equals(order.getOrderStatus()) && order.getPayStatus() != null
                    && order.getPayStatus().getCode() == 1 && order.getTotalAmount() != null
                    && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                    upsertRevenueDraft("charging", sourceType, order.getId(), order.getOrderNo(), null, null,
                        yuanToCents(order.getTotalAmount()), order.getPayTime());
                }
            }
            case "maintenance_order" -> {
                DistMaintenanceOrder order = maintenanceOrderService.getById(sourceId);
                if (order != null && "3".equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())
                    && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                    upsertRevenueDraft("onsite_maintenance", sourceType, order.getId(), order.getOrderNo(),
                        order.getCarOrderId(), order.getVehicleId(), yuanToCents(order.getTotalAmount()), order.getFinishTime());
                }
            }
            case "rescue_order" -> {
                DistRescueOrder order = rescueOrderService.getById(sourceId);
                if (order != null && "3".equals(order.getOrderStatus()) && "1".equals(order.getPayStatus())
                    && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                    upsertRevenueDraft("road_rescue", sourceType, order.getId(), order.getOrderNo(), null, null,
                        yuanToCents(order.getTotalAmount()), order.getFinishTime());
                }
            }
            default -> throw new ServiceException("不支持的独立利润来源: " + sourceType);
        }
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
                                    Long carOrderId, Long vehicleId, long revenueCents, LocalDateTime occurredTime) {
        String key = "auto:" + sourceType + ":" + sourceId + ":revenue";
        if (profitItemMapper.selectCount(new LambdaQueryWrapper<DistProfitItem>()
            .eq(DistProfitItem::getIdempotencyKey, key)) > 0) {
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
        item.setCostCents(0L);
        item.setMarginBaseCents(revenueCents);
        item.setEntryMode("auto");
        item.setItemStatus("draft");
        item.setOccurredTime(occurredTime == null ? LocalDateTime.now() : occurredTime);
        item.setRemark("已导入可证明的客户实收，直接成本资料不完整，需财务补录后确认");
        item.setCreateBy("finance-sync");
        try {
            profitItemMapper.insert(item);
        } catch (DuplicateKeyException ignored) {
            // 补偿任务并发执行时由幂等键保证来源只导入一次。
        }
    }

    public IPage<IncomeAllocationVO> listAllocations(IncomeAllocationQueryDTO query) {
        accessPolicy.assertFinanceAccess();
        IncomeAllocationQueryDTO safe = query == null ? new IncomeAllocationQueryDTO() : query;
        LambdaQueryWrapper<DistIncomeAllocation> wrapper = new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(safe.getOrderId() != null, DistIncomeAllocation::getOrderId, safe.getOrderId())
            .eq(safe.getBeneficiaryUserId() != null, DistIncomeAllocation::getBeneficiaryUserId, safe.getBeneficiaryUserId())
            .eq(StringUtils.isNotEmpty(safe.getRoleLevel()), DistIncomeAllocation::getRoleLevel, safe.getRoleLevel())
            .eq(StringUtils.isNotEmpty(safe.getBenefitType()), DistIncomeAllocation::getBenefitType, safe.getBenefitType())
            .eq(StringUtils.isNotEmpty(safe.getAllocationStatus()), DistIncomeAllocation::getAllocationStatus, safe.getAllocationStatus())
            .eq(StringUtils.isNotEmpty(safe.getSettlementMode()), DistIncomeAllocation::getSettlementMode, safe.getSettlementMode())
            .orderByDesc(DistIncomeAllocation::getEligibleTime).orderByDesc(DistIncomeAllocation::getId);
        return allocationMapper.selectPage(new Page<>(PageUtils.normalizePageNum(safe.getPageNum()),
            PageUtils.normalizePageSize(safe.getPageSize(), 20, 200)), wrapper).convert(this::toAllocationVO);
    }

    @Transactional(rollbackFor = Exception.class)
    public void adjustAllocation(Long id, IncomeAllocationAdjustDTO dto) {
        accessPolicy.assertFinanceAccess();
        DistIncomeAllocation allocation = allocationMapper.selectById(id);
        if (allocation == null || !Set.of(STATUS_PENDING, STATUS_ELIGIBLE, STATUS_BATCHED)
            .contains(allocation.getAllocationStatus())) {
            throw new ServiceException("仅未入账的收益归属允许调整");
        }
        if (STATUS_BATCHED.equals(allocation.getAllocationStatus())) {
            requireDraftDividendBatch(allocation.getBatchId());
        }
        long previousAmount = safeLong(allocation.getAdjustedAmountCents());
        long adjustedAmount = safeLong(dto.getAdjustedAmountCents());
        if (previousAmount == adjustedAmount) {
            throw new ServiceException("调整金额未发生变化，无需重复提交");
        }
        String operator = SecurityUtils.getUsername();
        LocalDateTime adjustedTime = LocalDateTime.now();
        String reason = dto.getReason().trim();
        DistIncomeAllocationAdjustment adjustment = new DistIncomeAllocationAdjustment();
        adjustment.setAllocationId(allocation.getId());
        adjustment.setPreviousAmountCents(previousAmount);
        adjustment.setAdjustedAmountCents(adjustedAmount);
        adjustment.setAdjustmentReason(reason);
        adjustment.setAdjustedBy(operator);
        adjustment.setAdjustedTime(adjustedTime);
        adjustment.setCreateBy(operator);
        allocationAdjustmentMapper.insert(adjustment);

        allocation.setAdjustedAmountCents(adjustedAmount);
        allocation.setAdjustmentReason(reason);
        allocation.setAdjustedBy(operator);
        allocation.setAdjustedTime(adjustedTime);
        allocation.setUpdateBy(operator);
        allocationMapper.updateById(allocation);
        if (allocation.getLedgerId() != null) {
            ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getId, allocation.getLedgerId())
                .eq(DistFinanceLedger::getLedgerStatus, "available")
                .set(DistFinanceLedger::getAmountCents, adjustedAmount)
                .set(DistFinanceLedger::getRemark, reason));
        }
        if (STATUS_BATCHED.equals(allocation.getAllocationStatus())) {
            refreshDividendDraftTotals(allocation.getBatchId());
        }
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

    @Transactional(rollbackFor = Exception.class)
    public Long createDividendBatch(DividendBatchCreateDTO dto) {
        accessPolicy.assertFinanceAccess();
        LocalDate month = normalizeClosedMonth(dto.getPeriodMonth());
        if (dividendBatchMapper.selectCount(new LambdaQueryWrapper<DistDividendBatch>()
            .eq(DistDividendBatch::getPeriodMonth, month)) > 0) {
            throw new ServiceException("该月份已经创建分红批次");
        }
        List<DistIncomeAllocation> allocations = loadMonthlyAllocations(month, null);
        if (allocations.isEmpty()) {
            throw new ServiceException("该月份没有可封账的区域分红");
        }
        DistDividendBatch batch = new DistDividendBatch();
        batch.setBatchNo("DB" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        batch.setPeriodMonth(month);
        batch.setBatchStatus("draft");
        batch.setAllocationCount(allocations.size());
        batch.setGrossAmountCents(allocations.stream().mapToLong(item -> safeLong(item.getAdjustedAmountCents())).sum());
        batch.setTaxAmountCents(0L);
        batch.setNetAmountCents(batch.getGrossAmountCents());
        batch.setRemark(dto.getRemark());
        batch.setCreateBy(SecurityUtils.getUsername());
        dividendBatchMapper.insert(batch);

        List<DistDividendBatchItem> items = groupDividendItems(batch.getId(), allocations);
        batch.setBeneficiaryCount(items.size());
        dividendBatchMapper.updateById(batch);
        Map<String, Long> itemIds = new LinkedHashMap<>();
        for (DistDividendBatchItem item : items) {
            item.setCreateBy(SecurityUtils.getUsername());
            dividendBatchItemMapper.insert(item);
            itemIds.put(dividendKey(item.getBeneficiaryUserId(), item.getRoleLevel()), item.getId());
        }
        for (DistIncomeAllocation allocation : allocations) {
            int updated = allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getId, allocation.getId())
                .eq(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
                .isNull(DistIncomeAllocation::getBatchId)
                .set(DistIncomeAllocation::getAllocationStatus, STATUS_BATCHED)
                .set(DistIncomeAllocation::getBatchId, batch.getId())
                .set(DistIncomeAllocation::getBatchItemId,
                    itemIds.get(dividendKey(allocation.getBeneficiaryUserId(), allocation.getRoleLevel()))));
            if (updated != 1) {
                throw new ServiceException("分红归属状态已变化，请重新创建批次");
            }
        }
        return batch.getId();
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
            item.setUpdateBy(SecurityUtils.getUsername());
            dividendBatchItemMapper.updateById(item);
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
        batch.setSettledBy(SecurityUtils.getUsername());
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

    /** 代理角色端只读取已经封账的本人月度汇总，返回模型没有订单字段。 */
    public IPage<MonthlyDividendVO> listMyMonthlyDividends(Long userId, Integer pageNum, Integer pageSize) {
        DistUser current = distUserMapper.selectById(userId);
        if (current == null || !Set.of(DistUserRoleType.PROVINCE_AGENT, DistUserRoleType.CITY_AGENT,
            DistUserRoleType.DISTRICT_AGENT).contains(current.getRoleType())) {
            throw new ServiceException("仅省、市、区县代理可查看月度分红");
        }
        Page<DistDividendBatchItem> page = dividendBatchItemMapper.selectPage(new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 20, 100)), new LambdaQueryWrapper<DistDividendBatchItem>()
            .eq(DistDividendBatchItem::getBeneficiaryUserId, userId)
            .eq(DistDividendBatchItem::getItemStatus, "paid")
            .orderByDesc(DistDividendBatchItem::getId));
        List<Long> batchIds = page.getRecords().stream().map(DistDividendBatchItem::getBatchId).distinct().toList();
        Map<Long, DistDividendBatch> batches = batchIds.isEmpty() ? Map.of()
            : dividendBatchMapper.selectBatchIds(batchIds).stream()
                .collect(Collectors.toMap(DistDividendBatch::getId, Function.identity()));
        return page.convert(item -> {
            DistDividendBatch batch = batches.get(item.getBatchId());
            MonthlyDividendVO vo = new MonthlyDividendVO();
            vo.setId(item.getId());
            vo.setPeriodMonth(batch == null ? null : batch.getPeriodMonth());
            vo.setRoleLevel(item.getRoleLevel());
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

    /** 普通结算单确认时按入账月份累计核税并固化快照。 */
    @Transactional(rollbackFor = Exception.class)
    public TaxResult calculateSettlementTax(DistFinanceSettlement settlement, List<DistFinanceLedger> ledgers,
                                            Long taxAdjustmentCents, String adjustmentReason) {
        if (settlement == null || ledgers == null || ledgers.isEmpty()) {
            throw new ServiceException("结算核税缺少台账数据");
        }
        String roleLevel = resolveRoleLevel(settlement.getBeneficiaryUserId(), ledgers.get(0));
        return calculateTax(settlement.getBeneficiaryUserId(), roleLevel, settlement.getLedgerType(),
            LocalDate.now().withDayOfMonth(1), settlement.getTotalAmountCents(), "settlement", settlement.getId(),
            taxAdjustmentCents, adjustmentReason);
    }

    /**
     * 结算单入账后生成一条负向代扣税台账。税前收益台账和代扣税台账必须作为同一组进入提现，
     * 这样既保留税前佣金支出事实，也能保证用户最终只能提取 netAmountCents。
     */
    @Transactional(rollbackFor = Exception.class)
    public void markSettlementPaid(DistFinanceSettlement settlement, List<DistFinanceLedger> grossLedgers) {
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
                taxLedger.setUpdateBy(SecurityUtils.getUsername());
                ledgerMapper.updateById(taxLedger);
            }
        }
        List<Long> ledgerIds = grossLedgers.stream().map(DistFinanceLedger::getId).toList();
        allocationMapper.update(null, new LambdaUpdateWrapper<DistIncomeAllocation>()
            .in(DistIncomeAllocation::getLedgerId, ledgerIds)
            .eq(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
            .set(DistIncomeAllocation::getAllocationStatus, STATUS_SETTLED)
            .set(DistIncomeAllocation::getUpdateBy, SecurityUtils.getUsername()));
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
        CarOrder order = allocation.getOrderId() == null ? null : carOrderService.getById(allocation.getOrderId());
        return order == null || !Boolean.FALSE.equals(order.getCommissionEligible());
    }

    /** 订单取消后保留原已入账事实；未结算归属直接失效，已结算归属生成下一期负向追偿。 */
    @Transactional(rollbackFor = Exception.class)
    public void invalidateCarOrderAllocations(CarOrder order) {
        List<DistIncomeAllocation> allocations = allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getOrderId, order.getId())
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
                createRecoveryAllocation(order, allocation);
            }
        }
        affectedDraftBatchIds.forEach(batchId -> refreshDividendDraftTotals(batchId, "finance-event"));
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
                DistFinanceLedger ledger = createNetLedger("commission", "new_car", "income_allocation_recovery",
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
        DistTaxAssessment existing = taxAssessmentMapper.selectOne(new LambdaQueryWrapper<DistTaxAssessment>()
            .eq(DistTaxAssessment::getSourceType, sourceType).eq(DistTaxAssessment::getSourceId, sourceId).last("LIMIT 1"));
        if (existing != null) {
            return new TaxResult(existing.getComputedTaxCents(), existing.getFinalTaxCents(),
                existing.getNetAmountCents(), existing.getRuleSnapshotJson());
        }
        // 锁定受益人主记录，使同一用户同月的两个结算事务串行计算累计免征额和已扣税额。
        DistUser beneficiary = distUserMapper.selectOne(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getId, beneficiaryId).last("FOR UPDATE"));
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
        assessment.setCreateBy(SecurityUtils.getUsername());
        taxAssessmentMapper.insert(assessment);
        return new TaxResult(computed, finalTax, net, snapshot);
    }

    private void upsertVehicleRevenueDraft(CarOrder order) {
        if (order.getTotalAmount() == null || order.getTotalAmount() <= 0 || order.getFinalPaymentPaidTime() == null) {
            return;
        }
        CarOrderInfo orderInfo = carOrderInfoMapper.selectById(order.getId());
        Long vehicleId = orderInfo == null ? null : orderInfo.getVehicleId();
        if (vehicleId == null) {
            CarVehicle vehicle = carVehicleMapper.selectOne(new LambdaQueryWrapper<CarVehicle>()
                .eq(CarVehicle::getLockedOrderId, order.getId()).last("LIMIT 1"));
            vehicleId = vehicle == null ? null : vehicle.getId();
        }

        // 落地总价只作为客户实收分母出现一次；裸车价才是车辆差价项的收入。
        long vehicleRevenue = orderInfo == null ? 0L : safeLong(orderInfo.getCarPriceCents());
        String vehicleRemark = vehicleRevenue > 0
            ? "已按裸车成交价导入车辆收入，采购成本需财务补录后确认"
            : "已导入客户实收分母，车辆成交价和采购成本资料不完整，需财务补录后确认";
        insertCarOrderProfitDraft(order, vehicleId, "vehicle_margin", vehicleRevenue,
            order.getTotalAmount(), vehicleRemark);

        // 上牌费有明确业务字段时单列收入；其金额已包含在落地实收中，不能再次增加利润率分母。
        long licenseRevenue = orderInfo == null ? 0L : safeLong(orderInfo.getConfirmedLicenseFeeCents());
        if (licenseRevenue > 0) {
            insertCarOrderProfitDraft(order, vehicleId, "license", licenseRevenue, 0L,
                "已按确认上牌费导入收入，上牌直接成本需财务补录后确认");
        }
    }

    private void insertCarOrderProfitDraft(CarOrder order, Long vehicleId, String category,
                                           long revenueCents, long marginBaseCents, String remark) {
        String key = "auto:car_order:" + category + ":" + order.getId();
        if (profitItemMapper.selectCount(new LambdaQueryWrapper<DistProfitItem>()
            .eq(DistProfitItem::getIdempotencyKey, key)) > 0) {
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
        item.setCostCents(0L);
        item.setMarginBaseCents(marginBaseCents);
        item.setEntryMode("auto");
        item.setItemStatus("draft");
        item.setOccurredTime(order.getFinalPaymentPaidTime());
        item.setRemark(remark);
        item.setCreateBy("finance-event");
        try {
            profitItemMapper.insert(item);
        } catch (DuplicateKeyException ignored) {
            // 同一订单事件并发消费时由幂等键保证同类利润草稿只生成一次。
        }
    }

    private void upsertAllocation(CarOrder order, DistBusinessAttributionSnapshotService.AttributionNode node,
                                  String roleLevel, String benefitType, long amountCents, String visibility,
                                  String settlementMode, boolean eligible, String ruleVersion,
                                  DistBusinessAttributionSnapshot snapshot) {
        if (!isEligibleNode(node) || amountCents <= 0) {
            return;
        }
        String key = "fixed:new_car:" + order.getId() + ":" + benefitType + ":" + node.getBeneficiaryUserId();
        DistIncomeAllocation allocation = allocationMapper.selectOne(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getIdempotencyKey, key).last("LIMIT 1"));
        if (allocation == null) {
            DistUser beneficiary = distUserMapper.selectById(node.getBeneficiaryUserId());
            allocation = new DistIncomeAllocation();
            allocation.setIdempotencyKey(key);
            allocation.setOrderId(order.getId());
            allocation.setOrderNo(order.getOrderNo());
            allocation.setBeneficiaryUserId(node.getBeneficiaryUserId());
            allocation.setBeneficiaryName(displayName(beneficiary));
            allocation.setStoreId(node.getBeneficiaryStoreId());
            allocation.setRoleLevel(roleLevel);
            allocation.setBenefitType(benefitType);
            allocation.setDefaultAmountCents(amountCents);
            allocation.setAdjustedAmountCents(amountCents);
            allocation.setAllocationStatus(eligible ? STATUS_ELIGIBLE : STATUS_PENDING);
            allocation.setVisibilityScope(visibility);
            allocation.setSettlementMode(settlementMode);
            allocation.setEligibleTime(eligible ? order.getDeliveredTime() : null);
            allocation.setRuleVersion(ruleVersion);
            Map<String, Object> attribution = new LinkedHashMap<>();
            attribution.put("snapshotId", snapshot.getId());
            attribution.put("snapshotRuleVersion", snapshot.getRuleVersion());
            attribution.put("node", node);
            allocation.setAttributionSnapshotJson(writeJson(attribution));
            allocation.setCreateBy("finance-event");
            try {
                allocationMapper.insert(allocation);
            } catch (DuplicateKeyException duplicate) {
                allocation = allocationMapper.selectOne(new LambdaQueryWrapper<DistIncomeAllocation>()
                    .eq(DistIncomeAllocation::getIdempotencyKey, key).last("LIMIT 1"));
            }
        } else if (eligible && STATUS_PENDING.equals(allocation.getAllocationStatus())) {
            allocation.setAllocationStatus(STATUS_ELIGIBLE);
            allocation.setEligibleTime(order.getDeliveredTime());
            allocation.setUpdateBy("finance-event");
            allocationMapper.updateById(allocation);
        }
        if (allocation != null && eligible && "order".equals(settlementMode) && allocation.getLedgerId() == null) {
            DistFinanceLedger ledger = createNetLedger("commission", "new_car", "income_allocation", allocation.getId(),
                order.getOrderNo(), allocation.getBeneficiaryUserId(), allocation.getBeneficiaryName(), allocation.getStoreId(),
                allocation.getAdjustedAmountCents(), order.getDeliveredTime(), allocation.getAttributionSnapshotJson(), "available");
            allocation.setLedgerId(ledger.getId());
            allocationMapper.updateById(allocation);
        }
    }

    private void ensureStoreMilestone(CarOrder order, DistBusinessAttributionSnapshotService.AttributionNode store,
                                      DeliveryRuleConfigDTO config, String ruleVersion,
                                      DistBusinessAttributionSnapshot snapshot) {
        int target = config.getStoreMilestoneOrderCount() == null ? 10 : config.getStoreMilestoneOrderCount();
        long achieved = allocationMapper.selectCount(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getStoreId, store.getBeneficiaryStoreId())
            .in(DistIncomeAllocation::getBenefitType, "store_direct", "store_assist")
            .in(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE, STATUS_BATCHED, STATUS_SETTLED));
        if (achieved < target) {
            return;
        }
        List<DistIncomeAllocation> qualifyingRows = allocationMapper.selectList(
            new LambdaQueryWrapper<DistIncomeAllocation>()
                .eq(DistIncomeAllocation::getStoreId, store.getBeneficiaryStoreId())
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
        String key = "milestone:store:" + store.getBeneficiaryStoreId() + ":" + target;
        if (allocationMapper.selectCount(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getIdempotencyKey, key)) > 0) {
            return;
        }
        DistUser beneficiary = distUserMapper.selectById(store.getBeneficiaryUserId());
        DistIncomeAllocation milestone = new DistIncomeAllocation();
        milestone.setIdempotencyKey(key);
        milestone.setOrderId(qualification.getOrderId());
        milestone.setOrderNo(qualification.getOrderNo());
        milestone.setBeneficiaryUserId(store.getBeneficiaryUserId());
        milestone.setBeneficiaryName(displayName(beneficiary));
        milestone.setStoreId(store.getBeneficiaryStoreId());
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
            "milestoneTarget", target, "qualificationOrderId", qualification.getOrderId())));
        milestone.setCreateBy("finance-event");
        try {
            allocationMapper.insert(milestone);
            DistFinanceLedger ledger = createNetLedger("commission", "new_car", "income_allocation", milestone.getId(),
                qualification.getOrderNo(), milestone.getBeneficiaryUserId(), milestone.getBeneficiaryName(), milestone.getStoreId(),
                reward, qualification.getEligibleTime(), milestone.getAttributionSnapshotJson(), "available");
            milestone.setLedgerId(ledger.getId());
            allocationMapper.updateById(milestone);
        } catch (DuplicateKeyException ignored) {
            // 门店第十单并发完成时唯一键保证生命周期内只发放一次。
        }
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
        LocalDateTime start = month.atStartOfDay();
        LocalDateTime end = month.plusMonths(1).atStartOfDay();
        return allocationMapper.selectList(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getSettlementMode, "monthly")
            .eq(DistIncomeAllocation::getVisibilityScope, "finance_only")
            .eq(DistIncomeAllocation::getAllocationStatus, STATUS_ELIGIBLE)
            .isNull(batchId == null, DistIncomeAllocation::getBatchId)
            .eq(batchId != null, DistIncomeAllocation::getBatchId, batchId)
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
            return existing;
        }
        DistFinanceLedger ledger = new DistFinanceLedger();
        ledger.setLedgerNo("FL" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        ledger.setIdempotencyKey(idempotency);
        ledger.setLedgerType(ledgerType);
        ledger.setBusinessType(businessType);
        ledger.setSourceType(sourceType);
        ledger.setSourceId(sourceId);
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

    private boolean isCarOrderEligible(CarOrder order) {
        return order.getFinalPaymentPaidTime() != null && order.getDeliveredTime() != null
            && order.getContractSignedTime() != null && order.getCancelledTime() == null
            && !Boolean.FALSE.equals(order.getCommissionEligible())
            && CarOrderStatus.COMPLETED.equals(order.getOrderStatus());
    }

    private boolean isEligibleNode(DistBusinessAttributionSnapshotService.AttributionNode node) {
        return node != null && Boolean.TRUE.equals(node.getEligible()) && node.getBeneficiaryUserId() != null;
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
        BeanUtils.copyProperties(item, vo);
        vo.setProfitCents(safeLong(item.getRevenueCents()) - safeLong(item.getCostCents()));
        return vo;
    }

    private IncomeAllocationVO toAllocationVO(DistIncomeAllocation item) {
        IncomeAllocationVO vo = new IncomeAllocationVO();
        BeanUtils.copyProperties(item, vo);
        return vo;
    }

    private DividendBatchVO toDividendBatchVO(DistDividendBatch item) {
        DividendBatchVO vo = new DividendBatchVO();
        BeanUtils.copyProperties(item, vo);
        return vo;
    }

    private DividendBatchItemVO toDividendItemVO(DistDividendBatchItem item) {
        DividendBatchItemVO vo = new DividendBatchItemVO();
        BeanUtils.copyProperties(item, vo);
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
