package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.service.DepartmentTaskScopePolicy;
import com.ruoyi.common.core.domain.entity.SysDept;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.mapper.SysDeptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Objects;

/** 后台整车订单的数据范围和经办人权限策略。 */
@Component
@RequiredArgsConstructor
class OrderAccessPolicy {

    private final SysDeptMapper sysDeptMapper;

    DepartmentTaskScopePolicy.Scope currentScope() {
        return DepartmentTaskScopePolicy.resolveCurrent();
    }

    /** 收款和交付会改变业务事实，只允许已经领取订单的实际经办人执行。 */
    void assertCurrentHandler(CarOrder order) {
        if (order.getHandlerSysUserId() == null
            || !Objects.equals(order.getHandlerSysUserId(), SecurityUtils.getUserId())) {
            throw new ServiceException("请先领取订单，仅订单经办人可确认收款或交付");
        }
    }

    /**
     * 未领取订单没有经办部门：全部数据范围可领取，“仅本人”工作台可领取未分派任务，
     * 部门范围和无范围账号不能通过订单 ID 越权抢单。
     */
    void assertUnassignedClaimable(DepartmentTaskScopePolicy.Scope scope) {
        if (scope.type() == DepartmentTaskScopePolicy.ScopeType.ALL
            || (scope.type() == DepartmentTaskScopePolicy.ScopeType.SELF && scope.includeUnassigned())) {
            return;
        }
        throw new ServiceException("当前数据范围不允许领取未分派订单");
    }

    void assertAccessible(CarOrder order) {
        DepartmentTaskScopePolicy.Scope scope = currentScope();
        if (scope.type() == DepartmentTaskScopePolicy.ScopeType.ALL) {
            return;
        }
        if (scope.type() == DepartmentTaskScopePolicy.ScopeType.SELF
            && (Objects.equals(order.getHandlerSysUserId(), scope.userId())
                || (scope.includeUnassigned() && order.getHandlerSysUserId() == null))) {
            return;
        }
        if (scope.type() == DepartmentTaskScopePolicy.ScopeType.DEPARTMENT
            && isDepartmentVisible(order.getHandlerDeptId(), scope)) {
            return;
        }
        throw new ServiceException("无权访问当前订单数据");
    }

    private boolean isDepartmentVisible(Long handlerDeptId, DepartmentTaskScopePolicy.Scope scope) {
        if (Objects.equals(handlerDeptId, scope.deptId())) {
            return true;
        }
        if (!scope.includeDescendants() || handlerDeptId == null) {
            return false;
        }
        SysDept handlerDept = sysDeptMapper.selectDeptById(handlerDeptId);
        String ancestors = handlerDept == null ? null : handlerDept.getAncestors();
        return ancestors != null && Arrays.asList(ancestors.split(","))
            .contains(String.valueOf(scope.deptId()));
    }
}
