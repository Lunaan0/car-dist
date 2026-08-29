package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.UserRoleDistributorStatus;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** 车主推广码的统一资格门禁；非车主角色继续按各自既有岗位规则推广。 */
@Service
public class DistributorEligibilityService {

    private final DistUserMapper userMapper;
    private final DistUserRoleService userRoleService;
    private final DistOrderMapper orderMapper;
    private final AgentActivationService agentActivationService;

    /** 保留三参数构造器，兼容既有单元测试与非 Spring 调用。 */
    public DistributorEligibilityService(DistUserMapper userMapper, DistUserRoleService userRoleService,
                                         DistOrderMapper orderMapper) {
        this(userMapper, userRoleService, orderMapper, null);
    }

    @Autowired
    public DistributorEligibilityService(DistUserMapper userMapper, DistUserRoleService userRoleService,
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
        if (!com.ruoyi.backend.utils.DistUserIdentitySupport.hasOwnerIdentity(user)) return true;
        DistUserRole role = userRoleService.getById(user.getId());
        if (role == null || !Boolean.TRUE.equals(role.getIsDistributor())
                || role.getDistributorStatus() != UserRoleDistributorStatus.EFFECTIVE) {
            return false;
        }
        return hasValidQualificationDeposit(user.getId());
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

    private boolean hasValidQualificationDeposit(Long userId) {
        return orderMapper.selectCount(new LambdaQueryWrapper<CarOrder>()
            .and(query -> query.eq(CarOrder::getCustomerUserId, userId)
                .or().eq(CarOrder::getUserId, userId))
            .isNotNull(CarOrder::getDepositPaidTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)) > 0;
    }
}
