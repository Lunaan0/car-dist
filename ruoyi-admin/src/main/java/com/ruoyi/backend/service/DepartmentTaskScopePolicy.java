package com.ruoyi.backend.service;

/**
 * 后台部门任务的数据范围策略。
 *
 * <p>该策略只解释 RuoYi {@code sys_role.data_scope} 的结果，不读取登录上下文，
 * 因而可以被任务列表、详情校验和指派校验一致复用。业务部门任务不使用分销组织树，
 * 防止 {@code dist_user} 的上下级范围意外扩大后台人员可见的订单数据。</p>
 */
public final class DepartmentTaskScopePolicy {

    private DepartmentTaskScopePolicy() {
    }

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
            return new Scope(ScopeType.ALL, userId, deptId, false);
        }
        if ("3".equals(dataScope) || "4".equals(dataScope)) {
            if (deptId == null) {
                return new Scope(ScopeType.NONE, userId, null, false);
            }
            return new Scope(ScopeType.DEPARTMENT, userId, deptId, false);
        }
        if ("5".equals(dataScope) && userId != null) {
            return new Scope(ScopeType.SELF, userId, deptId, true);
        }
        return new Scope(ScopeType.NONE, userId, deptId, false);
    }

    public enum ScopeType {
        ALL,
        DEPARTMENT,
        SELF,
        NONE
    }

    public record Scope(ScopeType type, Long userId, Long deptId, boolean includeUnassigned) {
    }
}
