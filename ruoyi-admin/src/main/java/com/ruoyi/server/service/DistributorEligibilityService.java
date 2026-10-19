package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.ContractBizType;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.UserRoleDistributorStatus;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 车主推广码的统一资格门禁；非车主角色继续按各自既有岗位规则推广。 */
@Service
public class DistributorEligibilityService {

    private final DistUserMapper userMapper;
    private final IDistUserRoleService userRoleService;
    private final DistOrderMapper orderMapper;
    private final AgentActivationService agentActivationService;
    private final DistContractSignRecordMapper contractSignRecordMapper;

    /** 保留三参数构造器，兼容既有单元测试与非 Spring 调用。 */
    public DistributorEligibilityService(DistUserMapper userMapper, IDistUserRoleService userRoleService,
                                         DistOrderMapper orderMapper) {
        this(userMapper, userRoleService, orderMapper, null, null);
    }

    /** 保留四参数构造器，兼容不需要合同查询能力的既有调用方。 */
    public DistributorEligibilityService(DistUserMapper userMapper, IDistUserRoleService userRoleService,
                                         DistOrderMapper orderMapper,
                                         AgentActivationService agentActivationService) {
        this(userMapper, userRoleService, orderMapper, agentActivationService, null);
    }

    @Autowired
    public DistributorEligibilityService(DistUserMapper userMapper, IDistUserRoleService userRoleService,
                                         DistOrderMapper orderMapper, AgentActivationService agentActivationService,
                                         DistContractSignRecordMapper contractSignRecordMapper) {
        this.userMapper = userMapper;
        this.userRoleService = userRoleService;
        this.orderMapper = orderMapper;
        this.agentActivationService = agentActivationService;
        this.contractSignRecordMapper = contractSignRecordMapper;
    }

    public boolean canPromote(Long userId) {
        if (userId == null) return false;
        DistUser user = userMapper.selectById(userId);
        return canPromote(user);
    }

    public boolean canPromote(DistUser user) {
        return getPromotionEligibility(user).canPromote();
    }

    /**
     * 为“我的”页同时返回服务端资格结果和当前需要完成的步骤。
     * 状态供界面展示和定位签约订单使用，实际推广操作仍以 canPromote 为准。
     */
    public PromotionEligibility getPromotionEligibility(DistUser user) {
        if (user == null || Boolean.TRUE.equals(user.getStatus())) {
            return new PromotionEligibility(false, "unavailable", null);
        }
        if (isAgentRole(user)) {
            boolean active = agentActivationService != null && isEffectiveAgent(user.getId());
            return new PromotionEligibility(active, active ? "active" : "unavailable", null);
        }
        // 由车主晋升的业务员仍保留车主微信身份，继续使用原车主分销资格，不能因角色转换绕过门槛。
        if (!com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(user)) {
            return new PromotionEligibility(true, "active", null);
        }

        List<CarOrder> paidDepositOrders = findValidPaidDepositOrders(user.getId());
        if (paidDepositOrders.isEmpty()) {
            return new PromotionEligibility(false, "deposit_required", null);
        }

        DistUserRole role = userRoleService.getById(user.getId());
        Long routeOrderId = preferredOrderId(role, paidDepositOrders);
        Set<Long> paidOrderIds = paidDepositOrders.stream()
            .map(CarOrder::getId)
            .filter(id -> id != null)
            .collect(Collectors.toCollection(HashSet::new));
        List<DistContractSignRecord> signedContracts = findSignedAuthorizationContracts(user.getId(), paidOrderIds);
        Long signedOrderId = signedAuthorizationOrderId(role, signedContracts, paidOrderIds);
        if (signedOrderId == null) {
            // 优先定位已经生成的待签合同，避免页面把用户带到另一个订单并继续生成重复合同。
            Long pendingOrderId = findPendingAuthorizationOrderId(user.getId(), paidOrderIds, routeOrderId);
            return new PromotionEligibility(false, "contract_required",
                pendingOrderId == null ? routeOrderId : pendingOrderId);
        }

        if (!hasEligibleDistributorRole(role)) {
            return new PromotionEligibility(false, "unavailable", signedOrderId);
        }
        return new PromotionEligibility(true, "active", signedOrderId);
    }

    private boolean isAgentRole(DistUser user) {
        return user.getRoleType() == DistUserRoleType.PROVINCE_AGENT
            || user.getRoleType() == DistUserRoleType.CITY_AGENT
            || user.getRoleType() == DistUserRoleType.DISTRICT_AGENT;
    }

    private boolean isEffectiveAgent(Long userId) {
        try {
            agentActivationService.requireEffective(userId);
            return true;
        } catch (ServiceException ex) {
            return false;
        }
    }

    public void assertCanPromote(DistUser user) {
        if (!canPromote(user)) {
            throw new ServiceException("推荐人的品牌分销资格未生效或已失效，推广码不可使用");
        }
    }

    public Long qualificationSourceOrderId(Long userId) {
        if (userId == null) return null;
        DistUser user = userMapper.selectById(userId);
        if (user != null && !com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(user)) {
            if (!canPromote(user)) return null;
            DistUserRole role = userRoleService.getById(userId);
            return role == null ? null : role.getDistributorSourceOrderId();
        }
        PromotionEligibility eligibility = getPromotionEligibility(user);
        return eligibility.canPromote() ? eligibility.qualificationOrderId() : null;
    }

    /** 定金退款会清空订单上的支付时间；仅保留仍有效的实付定金订单参与资格判断。 */
    private List<CarOrder> findValidPaidDepositOrders(Long userId) {
        return orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .and(query -> query.eq(CarOrder::getCustomerUserId, userId)
                .or().eq(CarOrder::getUserId, userId))
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .isNotNull(CarOrder::getDepositPaidTime)
            .orderByDesc(CarOrder::getId))
            .stream()
            .filter(order -> order.getId() != null && order.getDepositPaidTime() != null)
            .filter(order -> order.getOrderStatus() != CarOrderStatus.CANCELED)
            .toList();
    }

    /** 合同必须是当前车主本人、同一购车订单下已完成的分销授权合同。 */
    private List<DistContractSignRecord> findSignedAuthorizationContracts(Long userId, Set<Long> paidOrderIds) {
        if (contractSignRecordMapper == null || paidOrderIds.isEmpty()) return List.of();
        return contractSignRecordMapper.selectList(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getUserId, userId)
            .eq(DistContractSignRecord::getContractType, ContractType.DISTRIBUTOR_AUTHORIZATION)
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .eq(DistContractSignRecord::getBizType, ContractBizType.CAR_ORDER)
            .in(DistContractSignRecord::getBizId, paidOrderIds)
            .orderByDesc(DistContractSignRecord::getId));
    }

    private Long preferredOrderId(DistUserRole role, List<CarOrder> paidDepositOrders) {
        if (role != null && role.getDistributorSourceOrderId() != null
            && paidDepositOrders.stream().anyMatch(order -> role.getDistributorSourceOrderId().equals(order.getId()))) {
            return role.getDistributorSourceOrderId();
        }
        return paidDepositOrders.get(0).getId();
    }

    private Long signedAuthorizationOrderId(DistUserRole role, List<DistContractSignRecord> contracts,
                                            Set<Long> paidOrderIds) {
        Set<Long> signedOrderIds = contracts.stream()
            .map(DistContractSignRecord::getBizId)
            .filter(paidOrderIds::contains)
            .collect(Collectors.toSet());
        if (role != null && role.getDistributorSourceOrderId() != null
            && signedOrderIds.contains(role.getDistributorSourceOrderId())) {
            return role.getDistributorSourceOrderId();
        }
        return contracts.stream()
            .map(DistContractSignRecord::getBizId)
            .filter(paidOrderIds::contains)
            .findFirst()
            .orElse(null);
    }

    private Long findPendingAuthorizationOrderId(Long userId, Set<Long> paidOrderIds, Long preferredOrderId) {
        if (contractSignRecordMapper == null || paidOrderIds.isEmpty()) return null;
        List<DistContractSignRecord> pendingContracts = contractSignRecordMapper.selectList(
            new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getUserId, userId)
                .eq(DistContractSignRecord::getContractType, ContractType.DISTRIBUTOR_AUTHORIZATION)
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getBizType, ContractBizType.CAR_ORDER)
                .in(DistContractSignRecord::getBizId, paidOrderIds)
                .orderByDesc(DistContractSignRecord::getId));
        if (pendingContracts == null || pendingContracts.isEmpty()) return null;
        if (preferredOrderId != null && pendingContracts.stream()
            .anyMatch(record -> preferredOrderId.equals(record.getBizId()))) {
            return preferredOrderId;
        }
        return pendingContracts.stream()
            .map(DistContractSignRecord::getBizId)
            .filter(paidOrderIds::contains)
            .findFirst()
            .orElse(null);
    }

    private boolean hasEligibleDistributorRole(DistUserRole role) {
        return role != null && (role.getDistributorStatus() == UserRoleDistributorStatus.EFFECTIVE
            || role.getDistributorStatus() == UserRoleDistributorStatus.PENDING);
    }

    public record PromotionEligibility(boolean canPromote, String activationState, Long qualificationOrderId) {
    }
}
