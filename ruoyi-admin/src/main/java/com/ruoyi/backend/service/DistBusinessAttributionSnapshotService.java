package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.dto.CommissionBusinessRuleDTO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.UserRoleDistributorStatus;
import com.ruoyi.backend.mapper.DistBusinessAttributionSnapshotMapper;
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

/**
 * 业务收益归属快照服务。
 *
 * <p>收益消费者只能读取本快照，不允许在结算时重新查询当前上下级关系。没有快照的历史业务
 * 由补偿程序记入总部留存，避免把旧单误发给后来才绑定的人员。</p>
 */
@Service
@RequiredArgsConstructor
public class DistBusinessAttributionSnapshotService
    extends ServiceImpl<DistBusinessAttributionSnapshotMapper, DistBusinessAttributionSnapshot> {

    public static final String LEVEL_PROVINCE = "province";
    public static final String LEVEL_CITY = "city";
    public static final String LEVEL_DISTRICT = "district";
    public static final String LEVEL_STORE = "store";
    public static final String LEVEL_SALESMAN = "salesman";
    public static final String LEVEL_DISTRIBUTOR = "distributor";
    /** 非六级分佣层级；用于冻结“最近有效主管/平级截流”管理奖归属。 */
    public static final String LEVEL_MANAGER_SCOPE = "manager_scope";

    private static final List<String> LEVEL_ORDER = List.of(
        LEVEL_PROVINCE, LEVEL_CITY, LEVEL_DISTRICT, LEVEL_STORE, LEVEL_SALESMAN, LEVEL_DISTRIBUTOR
    );

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final DistUserRoleService distUserRoleService;
    private final StoreEmploymentService storeEmploymentService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final OwnerSalesmanAttributionService ownerSalesmanAttributionService;
    private final ObjectMapper objectMapper;

    /** 配件和售后下单前调用；没有购车业务员归属时抛出业务异常。 */
    public OwnerSalesmanAttributionService.ResolvedAttribution requireOwnerSalesmanAttribution(Long ownerUserId) {
        return ownerSalesmanAttributionService.resolveRequired(ownerUserId);
    }

    /**
     * 配件商城下单前仅校验已购车，不把业务员归属作为准入条件。
     * 归属缺失时仍创建配件订单，收益快照按空业务员归属保存，后续可由后台补齐历史归属。
     */
    public void requireOwnerCarOrder(Long ownerUserId) {
        ownerSalesmanAttributionService.requireCarOrder(ownerUserId);
    }

    /** 仅供明确允许无归属的兼容业务使用；车主四项服务的新订单统一调用强制校验入口。 */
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
        return capture(businessType, sourceType, sourceId, sourceNo, buyerUserId, storeId, salesmanId, true);
    }

    /**
     * 使用已经统一解析的车主业务员关系生成订单级收益快照。
     *
     * <p>该入口禁止再从车主资料或组织链回退业务员、门店。调用方应先按业务规则解析归属；
     * 配件商城只校验已购车，允许传入空归属以兼容未分配业务员的历史订单；维保、救援和新充电订单
     * 仍必须先通过 {@link #requireOwnerSalesmanAttribution(Long)} 得到非空归属。</p>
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
            attribution == null ? null : attribution.salesmanUserId(), false);
    }

    private DistBusinessAttributionSnapshot capture(String businessType,
                                                     String sourceType,
                                                     Long sourceId,
                                                     String sourceNo,
                                                     Long buyerUserId,
                                                     Long storeId,
                                                     Long salesmanId,
                                                     boolean allowBuyerFallback) {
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
        Map<String, DistUser> uplineByRole = allowBuyerFallback
            ? resolveUplineByRole(buyerUserId) : Map.of();

        List<AttributionNode> nodes = new ArrayList<>();
        nodes.add(node(LEVEL_PROVINCE, firstNonNull(
            store == null ? null : store.getProvinceAgentId(), userId(uplineByRole.get("province_agent"))), null));
        nodes.add(node(LEVEL_CITY, firstNonNull(
            store == null ? null : store.getCityAgentId(), userId(uplineByRole.get("city_agent"))), null));
        nodes.add(node(LEVEL_DISTRICT, firstNonNull(
            store == null ? null : store.getDistrictAgentId(), userId(uplineByRole.get("district_agent"))), null));

        AttributionNode storeNode = node(LEVEL_STORE,
            store == null ? userId(uplineByRole.get("store")) : store.getUserId(), resolvedStoreId);
        if (store != null && !"signed".equalsIgnoreCase(store.getContractStatus())) {
            storeNode.setEligible(false);
            storeNode.setIneligibleReason("store_contract_not_effective");
        }
        nodes.add(storeNode);

        Long resolvedSalesmanId = allowBuyerFallback
            ? firstNonNull(salesmanId, userId(uplineByRole.get("salesman"))) : salesmanId;
        nodes.add(node(LEVEL_SALESMAN, resolvedSalesmanId, resolvedStoreId));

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

        // 管理奖的平级截流点与六级归属在同一时刻冻结。后续晋升、转店或换绑不追溯历史订单。
        Long managerUserId = resolveManagerScope(buyerUserId, resolvedStoreId);
        nodes.add(node(LEVEL_MANAGER_SCOPE, managerUserId, resolvedStoreId));

        DistBusinessAttributionSnapshot snapshot = new DistBusinessAttributionSnapshot();
        snapshot.setBusinessType(businessType);
        snapshot.setSourceType(sourceType);
        snapshot.setSourceId(sourceId);
        snapshot.setSourceNo(sourceNo);
        snapshot.setBuyerUserId(buyerUserId);
        snapshot.setStoreId(resolvedStoreId);
        snapshot.setRuleVersion(resolveRuleVersion(businessType));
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
            DistUserRole role = distUserRoleService.getById(beneficiaryUserId);
            return role != null && Boolean.TRUE.equals(role.getIsMarketingMgr())
                && "effective".equals(role.getMgrStatus())
                && Boolean.TRUE.equals(role.getContractSigned());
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

    private Long resolveManagerScope(Long buyerUserId, Long orderStoreId) {
        // 推广归因只能沿 referrer_id 回溯，不能混用组织树 parent_id；从直属推广人开始寻找最近有效主管。
        List<DistUser> promotionChain = distUserService.tracePromotionUpline(buyerUserId);
        for (int index = 1; index < promotionChain.size(); index++) {
            DistUser user = promotionChain.get(index);
            if (user == null || user.getId() == null) {
                continue;
            }
            DistUserRole role = distUserRoleService.getById(user.getId());
            boolean effectiveManager = role != null
                && Boolean.TRUE.equals(role.getIsMarketingMgr())
                && "effective".equals(role.getMgrStatus())
                && Boolean.TRUE.equals(role.getContractSigned());
            if (effectiveManager
                && java.util.Objects.equals(orderStoreId, user.getStoreId())
                && storeEmploymentService.isEffectiveManager(user.getId(), orderStoreId)) {
                return user.getId();
            }
        }
        return null;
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
        // 注意：省/市/区代理、业务员层当前只校验账号是否停用，不校验代理合同/资质状态。
        // 门店层在 capture 主流程中额外校验 store.contractStatus，分销商层校验 distributorStatus，
        // 主管层校验 mgrStatus+contractSigned。代理合同字段明确后，可通过 refreshEligibility
        // 扩展 checkContractEligible 方法补充代理层合同校验，保持六级口径一致。
        return node;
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
