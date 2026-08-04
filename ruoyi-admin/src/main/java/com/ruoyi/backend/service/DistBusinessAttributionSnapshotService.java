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
    private final ObjectMapper objectMapper;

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
        Long resolvedStoreId = storeId != null ? storeId : buyer.getStoreId();
        DistStore store = resolvedStoreId == null ? null : distStoreService.getById(resolvedStoreId);
        Map<String, DistUser> uplineByRole = resolveUplineByRole(buyerUserId);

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

        Long resolvedSalesmanId = firstNonNull(salesmanId, userId(uplineByRole.get("salesman")));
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
        for (DistUser user : distUserService.traceUpline(buyerUserId)) {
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
