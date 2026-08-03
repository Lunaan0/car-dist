package com.ruoyi.backend.service;

import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 后台部门任务的数据范围策略。
 *
 * <p>该策略只解释 RuoYi {@code sys_role.data_scope} 的结果，不读取登录上下文，
 * 因而可以被任务列表、详情校验和指派校验一致复用。业务部门任务不使用分销组织树，
 * 防止 {@code dist_user} 的上下级范围意外扩大后台人员可见的订单数据。</p>
 */
@Component
@RequiredArgsConstructor
public class DepartmentTaskScopePolicy {

    private final SysUserMapper sysUserMapper;

    /**
     * 将 RuoYi 角色数据范围转换为部门任务查询范围。
     *
     * <p>任务未分派时，只有“仅本人”角色可以在本部门工作台领取；部门主管必须
     * 通过部门范围查看已分派任务。缺少部门归属的部门范围角色一律无数据，
     * 而不是退化为全量数据，以避免权限配置错误引发数据泄露。</p>
     *
     * @param dataScope RuoYi 角色数据范围，1=全部、3=本部门、4=本部门及以下、5=仅本人
     * @param userId 当前后台 sys_user.user_id
     * @param deptId 当前后台 sys_user.dept_id
     * @return 可用于构造任务 SQL 的范围对象
     */
    public static Scope resolve(String dataScope, Long userId, Long deptId) {
        if ("1".equals(dataScope)) {
            return new Scope(ScopeType.ALL, userId, deptId, false, true);
        }
        if ("3".equals(dataScope) || "4".equals(dataScope)) {
            if (deptId == null) {
                return new Scope(ScopeType.NONE, userId, null, false, false);
            }
            return new Scope(ScopeType.DEPARTMENT, userId, deptId, false, "4".equals(dataScope));
        }
        if ("5".equals(dataScope) && userId != null) {
            return new Scope(ScopeType.SELF, userId, deptId, true, false);
        }
        return new Scope(ScopeType.NONE, userId, deptId, false, false);
    }

    /** 按当前后台用户的所有角色选择最宽的数据范围，供各任务模块统一复用。 */
    public static Scope resolveCurrent() {
        if (SecurityUtils.isAdmin()) {
            return resolve("1", SecurityUtils.getUserId(), SecurityUtils.getDeptId());
        }
        var roles = SecurityUtils.getLoginUser().getUser().getRoles();
        if (roles == null || roles.isEmpty()) {
            // 部分轻量登录上下文不会预加载角色；缺少角色时按无数据处理，不能抛 NPE 或放宽权限。
            return resolve(null, SecurityUtils.getUserId(), SecurityUtils.getDeptId());
        }
        String dataScope = roles.stream()
            .map(role -> role.getDataScope())
            .filter(Objects::nonNull)
            .min((left, right) -> Integer.compare(scopePriority(left), scopePriority(right)))
            .orElse(null);
        return resolve(dataScope, SecurityUtils.getUserId(), SecurityUtils.getDeptId());
    }

    /**
     * 将当前范围转换为可处理后台用户 ID。
     *
     * <p>{@code null} 表示全量可见，空集合表示无数据；调用方必须保留这两个值的区别，
     * 不能把空集合当作未设置条件，否则会意外放宽数据权限。</p>
     */
    public List<Long> resolveCurrentHandlerIds() {
        return resolveHandlerIds(resolveCurrent());
    }

    List<Long> resolveHandlerIds(Scope scope) {
        return switch (scope.type()) {
            case ALL -> null;
            case NONE -> Collections.emptyList();
            case SELF -> List.of(scope.userId());
            case DEPARTMENT -> departmentUserIds(scope.deptId());
        };
    }

    /** 详情、更新与列表共用该判断，未分派任务是否可见由当前范围策略统一决定。 */
    public boolean canAccessCurrentHandler(Long handlerSysUserId) {
        return canAccessHandler(resolveCurrent(), handlerSysUserId);
    }

    boolean canAccessHandler(Scope scope, Long handlerSysUserId) {
        return switch (scope.type()) {
            case ALL -> true;
            case NONE -> false;
            case SELF -> Objects.equals(handlerSysUserId, scope.userId())
                || (scope.includeUnassigned() && handlerSysUserId == null);
            case DEPARTMENT -> departmentUserIds(scope.deptId()).contains(handlerSysUserId);
        };
    }

    private List<Long> departmentUserIds(Long deptId) {
        if (deptId == null) {
            return Collections.emptyList();
        }
        SysUser query = new SysUser();
        query.setDeptId(deptId);
        return sysUserMapper.selectUserList(query).stream()
            .map(SysUser::getUserId)
            .collect(Collectors.toList());
    }

    private static int scopePriority(String scope) {
        if ("1".equals(scope)) return 1;
        if ("4".equals(scope)) return 2;
        if ("3".equals(scope)) return 3;
        if ("5".equals(scope)) return 4;
        return 100;
    }

    public enum ScopeType {
        ALL,
        DEPARTMENT,
        SELF,
        NONE
    }

    public record Scope(ScopeType type, Long userId, Long deptId, boolean includeUnassigned,
                        boolean includeDescendants) {
    }
}
