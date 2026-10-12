package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistBusinessAttributionSnapshotService;
import com.ruoyi.server.service.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.server.entity.domain.DistAgentActivation;
import com.ruoyi.server.entity.domain.DistOpsWarningRecord;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.dto.CommissionBusinessRuleDTO;
import com.ruoyi.server.entity.dto.FixedNewCarCommissionRuleDTO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.UserRoleDistributorStatus;
import com.ruoyi.server.mapper.DistBusinessAttributionSnapshotMapper;
import com.ruoyi.server.mapper.DistOpsWarningRecordMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 业务收益归属快照服务。
 *
 * <p>收益消费者只能读取本快照，不允许在结算时重新查询当前上下级关系。没有快照的历史业务
 * 由补偿程序记入总部留存，避免把旧单误发给后来才绑定的人员。</p>
 */
@Service
@RequiredArgsConstructor
public class DistBusinessAttributionSnapshotServiceImpl
    extends ServiceImpl<DistBusinessAttributionSnapshotMapper, DistBusinessAttributionSnapshot> implements IDistBusinessAttributionSnapshotService {

    public static final String LEVEL_PROVINCE = "province";
    public static final String LEVEL_CITY = "city";
    public static final String LEVEL_DISTRICT = "district";
    public static final String LEVEL_STORE = "store";
    public static final String LEVEL_SALESMAN = "salesman";
    public static final String LEVEL_DISTRIBUTOR = "distributor";
    /** 非六级分佣层级；用于冻结“最近有效主管/平级截流”管理奖归属。 */
    public static final String LEVEL_MANAGER_SCOPE = "manager_scope";
    public static final String MODE_ORDINARY = "ordinary";
    public static final String MODE_OWNER_DIRECT = "owner_direct";
    public static final String MODE_SALESMAN_DIRECT = "salesman_direct";
    public static final String MODE_STORE_DIRECT = "store_direct";
    public static final String MODE_AGENT_DIRECT = "agent_direct";

    private static final List<String> LEVEL_ORDER = List.of(
        LEVEL_PROVINCE, LEVEL_CITY, LEVEL_DISTRICT, LEVEL_STORE, LEVEL_SALESMAN, LEVEL_DISTRIBUTOR
    );

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistUserRoleService distUserRoleService;
    private final IDistStoreEmploymentService storeEmploymentService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final FixedNewCarCommissionRuleService fixedNewCarCommissionRuleService;
    private final MarketingManagerTeamRuleService marketingManagerTeamRuleService;
    private final AgentActivationService agentActivationService;
    private final OwnerSalesmanAttributionService ownerSalesmanAttributionService;
    private final DistOpsWarningRecordMapper opsWarningRecordMapper;
    private final ObjectMapper objectMapper;

    /** 服务订单仍要求车主有购车事实，但允许没有业务员归属，并单独确定本单受益门店。 */
    public OwnerSalesmanAttributionService.ResolvedAttribution resolveOwnerOrderAttribution(
        Long ownerUserId, Long selectedStoreId) {
        return ownerSalesmanAttributionService.resolveForBusinessOrder(ownerUserId, selectedStoreId);
    }

    /**
     * 配件商城下单前仅校验已购车，不把业务员归属作为准入条件。
     * 归属缺失时仍创建配件订单，收益快照按空业务员归属保存，后续可由后台补齐历史归属。
     */
    public void requireOwnerCarOrder(Long ownerUserId) {
        ownerSalesmanAttributionService.requireCarOrder(ownerUserId);
    }

    /** 解析可选的业务员归属；调用方需自行执行其业务需要的购车资格校验。 */
    public OwnerSalesmanAttributionService.ResolvedAttribution findOwnerSalesmanAttribution(Long ownerUserId) {
        return ownerSalesmanAttributionService.resolveOptional(ownerUserId);
    }

    /**
     * 在业务主单创建事务中固化归属。重复调用返回原快照，不覆盖历史事实。
     */
    @Transactional(rollbackFor = Exception.class)
    public DistBusinessAttributionSnapshot capture(String businessType,
                                                   String sourceType,
                                                   Long sourceId,
                                                   String sourceNo,
                                                   Long buyerUserId,
                                                   Long storeId,
                                                   Long salesmanId) {
        return capture(businessType, sourceType, sourceId, sourceNo, buyerUserId, storeId, salesmanId, true, null);
    }

    /**
     * 使用已经统一解析的车主业务员关系生成订单级收益快照。
     *
     * <p>该入口禁止再从车主资料或组织链回退业务员、门店。调用方应先按业务规则解析归属；
     * 配件商城只校验已购车，允许传入空归属以兼容未分配业务员的历史订单；维保、救援和充电订单
     * 允许空业务员归属，但必须先用 {@link #resolveOwnerOrderAttribution(Long, Long)} 确定履约门店。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public DistBusinessAttributionSnapshot captureOwnerAttribution(
        String businessType,
        String sourceType,
        Long sourceId,
        String sourceNo,
        Long buyerUserId,
        OwnerSalesmanAttributionService.ResolvedAttribution attribution) {
        return capture(businessType, sourceType, sourceId, sourceNo, buyerUserId,
            attribution == null ? null : attribution.storeId(),
            attribution == null ? null : attribution.salesmanUserId(), false,
            missingSalesmanReason(attribution));
    }

    /**
     * 使用车主归属解析出的业务员，同时冻结业务订单实际履约门店。
     *
     * <p>车主历史购车归属中的门店与配件订单本次选择的履约门店可能不同；
     * 佣金台账按订单履约门店隔离，不能把车主归属门店误当成当前订单门店。
     * 业务员仍只取下单时解析出的归属，避免组织关系变化追溯改写佣金。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public DistBusinessAttributionSnapshot captureOwnerAttribution(
        String businessType,
        String sourceType,
        Long sourceId,
        String sourceNo,
        Long buyerUserId,
        OwnerSalesmanAttributionService.ResolvedAttribution attribution,
        Long fulfillmentStoreId) {
        return capture(businessType, sourceType, sourceId, sourceNo, buyerUserId,
            fulfillmentStoreId, attribution == null ? null : attribution.salesmanUserId(), false,
            missingSalesmanReason(attribution));
    }

    /**
     * 购车客户由业务员直推时，订单仍记录实际履约门店；门店和省市区代理收益改按推荐业务员
     * 在推荐发生时所属门店冻结。若推荐业务员没有门店，则这些组织节点保持不可分佣，避免
     * 错发给客户本次选择的提车门店及其区域代理。
     */
    @Transactional(rollbackFor = Exception.class)
    public DistBusinessAttributionSnapshot captureOwnerAttributionWithStoreOverride(
        String businessType,
        String sourceType,
        Long sourceId,
        String sourceNo,
        Long buyerUserId,
        OwnerSalesmanAttributionService.ResolvedAttribution attribution,
        Long fulfillmentStoreId,
        Long storeAndRegionAttributionStoreId) {
        return capture(businessType, sourceType, sourceId, sourceNo, buyerUserId,
            fulfillmentStoreId, attribution == null ? null : attribution.salesmanUserId(), false,
            missingSalesmanReason(attribution), true, storeAndRegionAttributionStoreId);
    }

    /**
     * 代理、门店自主拓客必须以履约门店冻结区域和门店收益归属；个人推广奖则单独记录。
     * 业务员、主管和原推广代理组织节点被明确排除，防止跨区订单混入历史团队业绩。
     */
    @Transactional(rollbackFor = Exception.class)
    public DistBusinessAttributionSnapshot captureIndependentDirectAttribution(
        String businessType, String sourceType, Long sourceId, String sourceNo, Long buyerUserId,
        Long fulfillmentStoreId, Long promoterUserId, String promoterRole, String attributionMode) {
        if (!MODE_AGENT_DIRECT.equals(attributionMode) && !MODE_STORE_DIRECT.equals(attributionMode)) {
            throw new ServiceException("独立直推订单归因模式不正确");
        }
        DistBusinessAttributionSnapshot snapshot = capture(businessType, sourceType, sourceId, sourceNo,
            buyerUserId, fulfillmentStoreId, null, false, null);
        List<AttributionNode> nodes = new ArrayList<>(readNodes(snapshot));
        for (AttributionNode node : nodes) {
            if (LEVEL_SALESMAN.equals(node.getLevelKey()) || LEVEL_MANAGER_SCOPE.equals(node.getLevelKey())
                || LEVEL_DISTRIBUTOR.equals(node.getLevelKey())) {
                node.setEligible(false);
                node.setIneligibleReason(attributionMode + "_excluded");
            }
        }
        snapshot.setAttributionMode(attributionMode);
        snapshot.setDirectPromoterUserId(promoterUserId);
        snapshot.setDirectPromoterRoleSnapshot(promoterRole);
        snapshot.setAttributionJson(writeNodes(nodes));
        snapshot.setUpdateBy("direct-promotion-order");
        updateById(snapshot);
        return snapshot;
    }

    /** 普通车主或业务员直推只补充个人推广人，不改变原有六级岗位归属。 */
    @Transactional(rollbackFor = Exception.class)
    public DistBusinessAttributionSnapshot tagDirectPromoter(String sourceType, Long sourceId,
                                                              Long promoterUserId, String promoterRole,
                                                              String attributionMode) {
        DistBusinessAttributionSnapshot snapshot = find(sourceType, sourceId);
        if (snapshot == null) return null;
        snapshot.setAttributionMode(StringUtils.isEmpty(attributionMode) ? MODE_ORDINARY : attributionMode);
        snapshot.setDirectPromoterUserId(promoterUserId);
        snapshot.setDirectPromoterRoleSnapshot(promoterRole);
        snapshot.setUpdateBy("direct-promotion-order");
        updateById(snapshot);
        return snapshot;
    }

    private String missingSalesmanReason(OwnerSalesmanAttributionService.ResolvedAttribution attribution) {
        if (attribution == null || attribution.salesmanUserId() != null || attribution.sourceType() == null) {
            return null;
        }
        return switch (attribution.sourceType()) {
            case "store_manager_referral" ->
                "no_salesman_store_manager_referral";
            case "selected_order_store" ->
                "no_salesman_selected_order_store";
            case "purchase_store_fallback" ->
                "no_salesman_purchase_store_fallback";
            default -> "no_effective_salesman";
        };
    }

    private DistBusinessAttributionSnapshot capture(String businessType,
                                                     String sourceType,
                                                     Long sourceId,
                                                     String sourceNo,
                                                     Long buyerUserId,
                                                     Long storeId,
                                                     Long salesmanId,
                                                     boolean allowBuyerFallback,
                                                     String missingSalesmanReason) {
        return capture(businessType, sourceType, sourceId, sourceNo, buyerUserId, storeId, salesmanId,
            allowBuyerFallback, missingSalesmanReason, false, null);
    }

    private DistBusinessAttributionSnapshot capture(String businessType,
                                                     String sourceType,
                                                     Long sourceId,
                                                     String sourceNo,
                                                     Long buyerUserId,
                                                     Long storeId,
                                                     Long salesmanId,
                                                     boolean allowBuyerFallback,
                                                     String missingSalesmanReason,
                                                     boolean overrideStoreAndRegionAttribution,
                                                     Long storeAndRegionAttributionStoreId) {
        if (StringUtils.isEmpty(businessType) || StringUtils.isEmpty(sourceType)
            || sourceId == null || buyerUserId == null) {
            throw new ServiceException("收益归属快照参数不完整");
        }
        DistBusinessAttributionSnapshot existing = find(sourceType, sourceId);
        if (existing != null) {
            return existing;
        }

        DistUser buyer = distUserService.getById(buyerUserId);
        if (buyer == null) {
            throw new ServiceException("收益归属快照的买方用户不存在");
        }
        Long resolvedStoreId = storeId != null ? storeId : (allowBuyerFallback ? buyer.getStoreId() : null);
        DistStore store = resolvedStoreId == null ? null : distStoreService.getById(resolvedStoreId);
        if (resolvedStoreId == null || store == null || !"0".equals(store.getStatus())) {
            recordMissingSourceStoreWarning(businessType, sourceType, sourceId, sourceNo, buyerUserId);
            throw new ServiceException("订单必须归属有效门店，请先选择履约门店");
        }
        Long resolvedStoreAndRegionAttributionStoreId = overrideStoreAndRegionAttribution
            ? storeAndRegionAttributionStoreId : resolvedStoreId;
        DistStore storeAndRegionAttributionStore = resolvedStoreAndRegionAttributionStoreId == null
            ? null
            : (Objects.equals(resolvedStoreAndRegionAttributionStoreId, resolvedStoreId)
                ? store : distStoreService.getById(resolvedStoreAndRegionAttributionStoreId));
        Map<String, DistUser> uplineByRole = allowBuyerFallback
            ? resolveUplineByRole(buyerUserId) : Map.of();

        List<AttributionNode> nodes = new ArrayList<>();
        // 区域分红必须在订单创建时已具备有效代理经营协议；后续补签不追溯历史订单。
        AttributionNode provinceNode = node(LEVEL_PROVINCE, firstNonNull(
            storeAndRegionAttributionStore == null ? null : storeAndRegionAttributionStore.getProvinceAgentId(),
            userId(uplineByRole.get("province_agent"))), resolvedStoreAndRegionAttributionStoreId);
        markMissingStoreAttribution(provinceNode, overrideStoreAndRegionAttribution,
            resolvedStoreAndRegionAttributionStoreId);
        if (resolvedStoreAndRegionAttributionStoreId != null) {
            markRegionalAgentEligibility(provinceNode, DistUserRoleType.PROVINCE_AGENT);
        }
        nodes.add(provinceNode);
        AttributionNode cityNode = node(LEVEL_CITY, firstNonNull(
            storeAndRegionAttributionStore == null ? null : storeAndRegionAttributionStore.getCityAgentId(),
            userId(uplineByRole.get("city_agent"))), resolvedStoreAndRegionAttributionStoreId);
        markMissingStoreAttribution(cityNode, overrideStoreAndRegionAttribution,
            resolvedStoreAndRegionAttributionStoreId);
        if (resolvedStoreAndRegionAttributionStoreId != null) {
            markRegionalAgentEligibility(cityNode, DistUserRoleType.CITY_AGENT);
        }
        nodes.add(cityNode);
        AttributionNode districtNode = node(LEVEL_DISTRICT, firstNonNull(
            storeAndRegionAttributionStore == null ? null : storeAndRegionAttributionStore.getDistrictAgentId(),
            userId(uplineByRole.get("district_agent"))), resolvedStoreAndRegionAttributionStoreId);
        markMissingStoreAttribution(districtNode, overrideStoreAndRegionAttribution,
            resolvedStoreAndRegionAttributionStoreId);
        if (resolvedStoreAndRegionAttributionStoreId != null) {
            markRegionalAgentEligibility(districtNode, DistUserRoleType.DISTRICT_AGENT);
        }
        nodes.add(districtNode);

        AttributionNode storeNode = node(LEVEL_STORE,
            storeAndRegionAttributionStore == null ? userId(uplineByRole.get("store"))
                : storeAndRegionAttributionStore.getUserId(), resolvedStoreAndRegionAttributionStoreId);
        markMissingStoreAttribution(storeNode, overrideStoreAndRegionAttribution,
            resolvedStoreAndRegionAttributionStoreId);
        if (storeAndRegionAttributionStore != null && !"0".equals(storeAndRegionAttributionStore.getStatus())) {
            storeNode.setEligible(false);
            storeNode.setIneligibleReason("store_not_active");
        } else if (storeAndRegionAttributionStore != null
            && !"signed".equalsIgnoreCase(storeAndRegionAttributionStore.getContractStatus())) {
            storeNode.setEligible(false);
            storeNode.setIneligibleReason("store_contract_not_effective");
        }
        nodes.add(storeNode);

        Long resolvedSalesmanId = allowBuyerFallback
            ? firstNonNull(salesmanId, userId(uplineByRole.get("salesman"))) : salesmanId;
        AttributionNode salesmanNode = node(LEVEL_SALESMAN, resolvedSalesmanId, resolvedStoreId);
        if (resolvedSalesmanId == null && StringUtils.isNotEmpty(missingSalesmanReason)) {
            salesmanNode.setIneligibleReason(missingSalesmanReason);
        }
        nodes.add(salesmanNode);

        Long distributorId = buyer.getReferrerId();
        AttributionNode distributorNode = node(LEVEL_DISTRIBUTOR, distributorId, resolvedStoreId);
        if (distributorId != null) {
            DistUserRole role = distUserRoleService.getById(distributorId);
            boolean effective = role != null && Boolean.TRUE.equals(role.getIsDistributor())
                && UserRoleDistributorStatus.EFFECTIVE.equals(role.getDistributorStatus());
            if (!effective) {
                distributorNode.setEligible(false);
                distributorNode.setIneligibleReason("distributor_contract_not_effective");
            }
        }
        nodes.add(distributorNode);

        // 管理奖只沿买方的推广关系冻结最近生效营销主管。命中主管后即停止向上，
        // 因而下级主管可以承接自己的团队订单，同时不会让同一订单继续穿透给上级主管。
        Long managerUserId = marketingManagerTeamRuleService.resolveNearestEffectiveManager(distributorId);
        nodes.add(node(LEVEL_MANAGER_SCOPE, managerUserId, resolvedStoreId));

        if (resolvedStoreId == null) {
            for (AttributionNode attributionNode : nodes) {
                // 管理奖只依据冻结的推广链和最近有效主管，和购车客户是否已绑定来源门店无关。
                // 其他分佣层级仍须保留来源门店门禁，避免无归属订单自动进入区域/门店分佣。
                if (!LEVEL_MANAGER_SCOPE.equals(attributionNode.getLevelKey())
                    && Boolean.TRUE.equals(attributionNode.getEligible())) {
                    attributionNode.setEligible(false);
                    attributionNode.setIneligibleReason("source_store_missing");
                }
            }
        }

        DistBusinessAttributionSnapshot snapshot = new DistBusinessAttributionSnapshot();
        snapshot.setBusinessType(businessType);
        snapshot.setSourceType(sourceType);
        snapshot.setSourceId(sourceId);
        snapshot.setSourceNo(sourceNo);
        snapshot.setBuyerUserId(buyerUserId);
        snapshot.setStoreId(resolvedStoreId);
        snapshot.setAttributionMode(MODE_ORDINARY);
        // 二手车复用新车规则键和金额；业务类型仍保留为 used_car，供台账和订单明细如实展示。
        String commissionRuleBusinessType = "used_car".equals(businessType) ? "new_car" : businessType;
        snapshot.setRuleVersion(resolveRuleVersion(commissionRuleBusinessType));
        if (List.of("new_car", "used_car").contains(businessType)) {
            FixedNewCarCommissionRuleDTO fixedRule = fixedNewCarCommissionRuleService.currentRuleForSnapshot();
            // 车辆销售计佣模式与金额规则在下单时冻结；百分比规则仍沿用尾款首次计佣时读取比例的既有口径。
            snapshot.setCommissionMode(Boolean.TRUE.equals(fixedRule.getFixedNewCarCommissionEnabled())
                ? "fixed" : "percentage");
            snapshot.setFixedCommissionRuleJson(writeFixedCommissionRule(fixedRule));
        }
        snapshot.setAttributionJson(writeNodes(nodes));
        snapshot.setCreateBy("business-create");
        try {
            save(snapshot);
            return snapshot;
        } catch (DuplicateKeyException duplicate) {
            DistBusinessAttributionSnapshot concurrent = find(sourceType, sourceId);
            if (concurrent != null) {
                return concurrent;
            }
            throw duplicate;
        }
    }

    public DistBusinessAttributionSnapshot find(String sourceType, Long sourceId) {
        if (StringUtils.isEmpty(sourceType) || sourceId == null) {
            return null;
        }
        return getOne(new LambdaQueryWrapper<DistBusinessAttributionSnapshot>()
            .eq(DistBusinessAttributionSnapshot::getSourceType, sourceType)
            .eq(DistBusinessAttributionSnapshot::getSourceId, sourceId)
            .last("LIMIT 1"), false);
    }

    /** 免费赠车保留原归属快照用于审计，但把所有节点统一标记为不可计奖。 */
    @Transactional(rollbackFor = Exception.class)
    public void excludeAll(String sourceType, Long sourceId, String reason) {
        DistBusinessAttributionSnapshot snapshot = find(sourceType, sourceId);
        if (snapshot == null) return;
        List<AttributionNode> nodes = new ArrayList<>(readNodes(snapshot));
        nodes.forEach(node -> {
            node.setEligible(false);
            node.setIneligibleReason(reason);
        });
        snapshot.setAttributionJson(writeNodes(nodes));
        snapshot.setUpdateBy("free-car-redemption");
        updateById(snapshot);
    }

    /**
     * 缺少来源门店时生成财务核查预警。预警与业务来源一一对应，重复消费同一事件不会重复建单。
     */
    private void recordMissingSourceStoreWarning(String businessType, String sourceType, Long sourceId,
                                                 String sourceNo, Long buyerUserId) {
        String warningCode = "FINANCE-SOURCE-STORE:" + sourceType + ":" + sourceId;
        if (opsWarningRecordMapper.selectCount(new LambdaQueryWrapper<DistOpsWarningRecord>()
            .eq(DistOpsWarningRecord::getWarningCode, warningCode)) > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        DistOpsWarningRecord warning = new DistOpsWarningRecord();
        warning.setWarningCode(warningCode);
        warning.setWarningType("finance_source_store_missing");
        warning.setWarningName("收益来源门店缺失");
        warning.setSeverity("high");
        warning.setWarningStatus("active");
        warning.setBusinessType(businessType);
        warning.setBusinessId(sourceId);
        warning.setBusinessNo(sourceNo);
        warning.setSubjectUserId(buyerUserId);
        warning.setWarningTitle("订单收益来源门店待核查");
        warning.setWarningContent("订单未能解析出有效来源门店，区域收益已停止自动生成，请财务核查归属后处理。");
        warning.setFirstDetectedTime(now);
        warning.setLastDetectedTime(now);
        warning.setCreateBy("business-create");
        try {
            opsWarningRecordMapper.insert(warning);
        } catch (DuplicateKeyException ignored) {
            // 同一业务并发创建快照时，由 warning_code 唯一索引保证只保留一条核查事项。
        }
    }

    /**
     * 在合同/资质状态变更后刷新归属节点的 eligible 标记。
     *
     * <p>capture 阶段为幂等不覆盖，门店/分销商在订单创建时若未签合同会被标记
     * eligible=false 并冻结进快照，导致后续补签合同后该订单门店层级佣金永远
     * 进入总部留存。本方法仅对“合同状态类” ineligible 节点按最新合同/资质
     * 状态重算 eligible，不改动 beneficiaryUserId 等历史事实，避免组织关系
     * 变更后被追溯重算给后来才绑定的人员。</p>
     *
     * @return 刷新后的快照；若来源不存在或无合同状态类 ineligible 节点，返回原快照
     */
    @Transactional(rollbackFor = Exception.class)
    public DistBusinessAttributionSnapshot refreshEligibility(String sourceType, Long sourceId) {
        DistBusinessAttributionSnapshot snapshot = find(sourceType, sourceId);
        if (snapshot == null) {
            return null;
        }
        List<AttributionNode> nodes = new ArrayList<>(readNodes(snapshot));
        boolean changed = false;
        for (AttributionNode node : nodes) {
            if (node == null || node.getBeneficiaryUserId() == null) {
                continue;
            }
            // 仅刷新合同状态类 ineligible 节点；账号停用、missing_level 等不在此处理。
            String reason = node.getIneligibleReason();
            if (!isContractStatusReason(reason)) {
                continue;
            }
            boolean nowEligible = checkContractEligible(node.getLevelKey(), node.getBeneficiaryUserId(),
                node.getBeneficiaryStoreId());
            if (nowEligible != Boolean.TRUE.equals(node.getEligible())) {
                node.setEligible(nowEligible);
                node.setIneligibleReason(nowEligible ? null : reason);
                node.setCapturedAt(LocalDateTime.now());
                changed = true;
            }
        }
        if (changed) {
            snapshot.setAttributionJson(writeNodes(nodes));
            updateById(snapshot);
        }
        return snapshot;
    }

    private void markMissingStoreAttribution(AttributionNode node, boolean overrideStoreAndRegionAttribution,
                                             Long storeAndRegionAttributionStoreId) {
        if (overrideStoreAndRegionAttribution && storeAndRegionAttributionStoreId == null && node != null) {
            node.setEligible(false);
            node.setIneligibleReason("salesman_referrer_store_missing");
        }
    }

    /** 判断是否为合同/资质状态类失效原因（区别于 beneficiary_inactive、missing_level 等永久性失效）。 */
    private boolean isContractStatusReason(String reason) {
        return "store_contract_not_effective".equals(reason)
            || "distributor_contract_not_effective".equals(reason)
            || "manager_contract_not_effective".equals(reason);
    }

    /** 按层级重新校验合同/资质状态；仅对合同状态类节点有意义。 */
    private boolean checkContractEligible(String levelKey, Long beneficiaryUserId, Long storeId) {
        if (beneficiaryUserId == null) {
            return false;
        }
        DistUser user = distUserService.getById(beneficiaryUserId);
        if (user == null || Boolean.TRUE.equals(user.getStatus())) {
            return false;
        }
        if (LEVEL_STORE.equals(levelKey)) {
            if (storeId == null) {
                return false;
            }
            DistStore store = distStoreService.getById(storeId);
            return store != null && "signed".equalsIgnoreCase(store.getContractStatus());
        }
        if (LEVEL_DISTRIBUTOR.equals(levelKey)) {
            DistUserRole role = distUserRoleService.getById(beneficiaryUserId);
            return role != null && Boolean.TRUE.equals(role.getIsDistributor())
                && UserRoleDistributorStatus.EFFECTIVE.equals(role.getDistributorStatus());
        }
        if (LEVEL_MANAGER_SCOPE.equals(levelKey)) {
            DistUser manager = distUserService.getById(beneficiaryUserId);
            DistUserRole role = distUserRoleService.getById(beneficiaryUserId);
            return marketingManagerTeamRuleService.isEffectiveManager(manager, role);
        }
        return true;
    }

    public List<AttributionNode> readNodes(DistBusinessAttributionSnapshot snapshot) {
        if (snapshot == null || StringUtils.isEmpty(snapshot.getAttributionJson())) {
            return List.of();
        }
        try {
            return objectMapper.readValue(snapshot.getAttributionJson(), new TypeReference<List<AttributionNode>>() { });
        } catch (JsonProcessingException exception) {
            throw new ServiceException("收益归属快照格式损坏");
        }
    }

    /**
     * 读取订单创建时冻结的车辆销售固定分佣金额。
     *
     * <p>老订单在此字段上线前已经创建，返回 null 交由财务同步服务做一次性补齐；新订单不得
     * 回退到当前配置，否则配置变更会改写已创建订单的实际收益。</p>
     */
    public FixedNewCarCommissionRuleDTO readFixedCommissionRule(DistBusinessAttributionSnapshot snapshot) {
        if (snapshot == null || StringUtils.isEmpty(snapshot.getFixedCommissionRuleJson())) {
            return null;
        }
        try {
            return objectMapper.readValue(snapshot.getFixedCommissionRuleJson(), FixedNewCarCommissionRuleDTO.class);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("车辆销售固定分佣快照格式损坏");
        }
    }

    /** 为存量未完成订单补齐一次性固定规则快照，不覆盖已经冻结过的历史金额。 */
    @Transactional(rollbackFor = Exception.class)
    public FixedNewCarCommissionRuleDTO ensureFixedCommissionRule(DistBusinessAttributionSnapshot snapshot) {
        FixedNewCarCommissionRuleDTO existing = readFixedCommissionRule(snapshot);
        if (existing != null) {
            return existing;
        }
        FixedNewCarCommissionRuleDTO current = fixedNewCarCommissionRuleService.currentRuleForSnapshot();
        snapshot.setFixedCommissionRuleJson(writeFixedCommissionRule(current));
        updateById(snapshot);
        return current;
    }

    private Map<String, DistUser> resolveUplineByRole(Long buyerUserId) {
        Map<String, DistUser> result = new LinkedHashMap<>();
        for (DistUser user : distUserService.traceUpline(buyerUserId)) {
            DistUserRoleType roleType = user.getRoleType();
            if (roleType != null) {
                result.putIfAbsent(roleType.getCode(), user);
            }
        }
        return result;
    }

    private AttributionNode node(String levelKey, Long userId, Long storeId) {
        AttributionNode node = new AttributionNode();
        node.setLevelKey(levelKey);
        node.setBeneficiaryUserId(userId);
        node.setBeneficiaryStoreId(storeId);
        node.setEligible(userId != null);
        node.setCapturedAt(LocalDateTime.now());
        if (userId == null) {
            node.setIneligibleReason("missing_level");
            return node;
        }
        DistUser user = distUserService.getById(userId);
        if (user == null || Boolean.TRUE.equals(user.getStatus())) {
            node.setEligible(false);
            node.setIneligibleReason("beneficiary_inactive");
        }
        return node;
    }

    /** 区域层状态属于下单时事实，不纳入后续 refreshEligibility，避免补签后追溯分红。 */
    private void markRegionalAgentEligibility(AttributionNode node, DistUserRoleType expectedRoleType) {
        if (node == null || node.getBeneficiaryUserId() == null || !Boolean.TRUE.equals(node.getEligible())) {
            return;
        }
        // 区域收益必须能够回溯到订单来源门店；缺失来源时只保留快照事实，不自动生成可结算节点。
        if (node.getBeneficiaryStoreId() == null) {
            node.setEligible(false);
            node.setIneligibleReason("source_store_missing");
            return;
        }
        DistStore sourceStore = distStoreService.getById(node.getBeneficiaryStoreId());
        if (sourceStore == null || !"0".equals(sourceStore.getStatus())
            || !"signed".equalsIgnoreCase(sourceStore.getContractStatus())) {
            node.setEligible(false);
            node.setIneligibleReason("source_store_contract_not_effective");
            return;
        }
        DistUser agent = distUserService.getById(node.getBeneficiaryUserId());
        DistAgentActivation activation = agent == null ? null : agentActivationService.getByUserId(agent.getId());
        boolean effective = agent != null && !Boolean.TRUE.equals(agent.getStatus())
            && expectedRoleType == agent.getRoleType() && activation != null
            && AgentActivationService.EFFECTIVE.equals(activation.getActivationStatus());
        if (!effective) {
            node.setEligible(false);
            node.setIneligibleReason("region_agent_not_effective");
        }
    }

    private String resolveRuleVersion(String businessType) {
        CommissionBusinessRuleDTO rule = deliveryRuleConfigService.getConfig().getBusinessRules().stream()
            .filter(item -> businessType.equals(item.getBusinessType()))
            .findFirst().orElse(null);
        try {
            String json = objectMapper.writeValueAsString(rule);
            return "RULE-" + Integer.toUnsignedString(json.hashCode(), 16).toUpperCase();
        } catch (JsonProcessingException exception) {
            throw new ServiceException("收益规则版本快照失败");
        }
    }

    private String writeNodes(List<AttributionNode> nodes) {
        try {
            return objectMapper.writeValueAsString(nodes);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("收益归属快照序列化失败");
        }
    }

    private String writeFixedCommissionRule(FixedNewCarCommissionRuleDTO rule) {
        try {
            return objectMapper.writeValueAsString(rule);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("车辆销售固定分佣快照序列化失败");
        }
    }

    private Long userId(DistUser user) {
        return user == null ? null : user.getId();
    }

    private Long firstNonNull(Long preferred, Long fallback) {
        return preferred != null ? preferred : fallback;
    }

    @Data
    public static class AttributionNode {
        private String levelKey;
        private Long beneficiaryUserId;
        private Long beneficiaryStoreId;
        private Boolean eligible;
        private String ineligibleReason;
        private LocalDateTime capturedAt;
    }
}
