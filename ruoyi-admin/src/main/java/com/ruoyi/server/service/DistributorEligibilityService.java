package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.UserRoleDistributorStatus;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/** 车主推广码的统一资格门禁；非车主角色继续按各自既有岗位规则推广。 */
@Service
public class DistributorEligibilityService {

    private final DistUserMapper userMapper;
    private final IDistUserRoleService userRoleService;
    private final DistOrderMapper orderMapper;
    private final AgentActivationService agentActivationService;

    /** 保留三参数构造器，兼容既有单元测试与非 Spring 调用。 */
    public DistributorEligibilityService(DistUserMapper userMapper, IDistUserRoleService userRoleService,
                                         DistOrderMapper orderMapper) {
        this(userMapper, userRoleService, orderMapper, null);
    }

    @Autowired
    public DistributorEligibilityService(DistUserMapper userMapper, IDistUserRoleService userRoleService,
                                         DistOrderMapper orderMapper, AgentActivationService agentActivationService) {
        this.userMapper = userMapper;
        this.userRoleService = userRoleService;
        this.orderMapper = orderMapper;
        this.agentActivationService = agentActivationService;
    }

    public boolean canPromote(Long userId) {
        if (userId == null) return false;
        DistUser user = userMapper.selectById(userId);
        return canPromote(user);
    }

    public boolean canPromote(DistUser user) {
        if (user == null || Boolean.TRUE.equals(user.getStatus())) return false;
        if (isAgentRole(user)) {
            return agentActivationService != null
                && isEffectiveAgent(user.getId());
        }
        // 由车主晋升的业务员仍保留车主微信身份，继续使用原车主分销资格，不能因角色转换绕过门槛。
        if (!com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(user)) return true;
        DistUserRole role = userRoleService.getById(user.getId());
        // 旧订单可能已付定金但仍保留在新授权合同流程写入的 PENDING 状态；
        // 定金到账本身即满足推广资格，合同签署不再是二维码的额外门槛。
        if (role == null || role.getDistributorStatus() == null
                || (role.getDistributorStatus() != UserRoleDistributorStatus.EFFECTIVE
                    && role.getDistributorStatus() != UserRoleDistributorStatus.PENDING)) {
            return false;
        }
        return hasValidQualificationOrder(user.getId());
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
        if (!canPromote(userId)) return null;
        DistUserRole role = userRoleService.getById(userId);
        return role == null ? null : role.getDistributorSourceOrderId();
    }

    /** 已签购车合同的赠车订单与已付定金订单都可作为授权合同的业务前提。 */
    private boolean hasValidQualificationOrder(Long userId) {
        List<CarOrder> candidates = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .and(query -> query.eq(CarOrder::getCustomerUserId, userId)
                .or().eq(CarOrder::getUserId, userId))
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED));
        return candidates.stream().anyMatch(order -> order.getDepositPaidTime() != null
            || (PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getContractSignedTime() != null));
    }
}
