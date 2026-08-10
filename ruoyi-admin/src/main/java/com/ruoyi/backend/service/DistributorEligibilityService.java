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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 车主推广码的统一资格门禁；非车主角色继续按各自既有岗位规则推广。 */
@Service
@RequiredArgsConstructor
public class DistributorEligibilityService {

    private final DistUserMapper userMapper;
    private final DistUserRoleService userRoleService;
    private final DistOrderMapper orderMapper;

    public boolean canPromote(Long userId) {
        if (userId == null) return false;
        DistUser user = userMapper.selectById(userId);
        return canPromote(user);
    }

    public boolean canPromote(DistUser user) {
        if (user == null || Boolean.TRUE.equals(user.getStatus())) return false;
        // 业务员、门店和区域代理不是“5000元定金激活车主分销商”这条规则的适用对象。
        if (user.getRoleType() != DistUserRoleType.OWNER) return true;
        DistUserRole role = userRoleService.getById(user.getId());
        if (role == null || !Boolean.TRUE.equals(role.getIsDistributor())
                || role.getDistributorStatus() != UserRoleDistributorStatus.EFFECTIVE) {
            return false;
        }
        return hasValidQualificationDeposit(user.getId());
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
