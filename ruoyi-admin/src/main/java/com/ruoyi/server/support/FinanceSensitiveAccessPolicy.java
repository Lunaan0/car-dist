package com.ruoyi.server.support;

import com.ruoyi.common.utils.SecurityUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

/**
 * 利润、订单级区域分红和核税数据的服务层访问边界。
 *
 * <p>Controller 权限用于阻止普通 HTTP 调用；本策略继续限制内部服务调用，避免今后新增入口时
 * 只依赖菜单授权而把敏感财务数据暴露给门店或区域代理。</p>
 */
@Component
public class FinanceSensitiveAccessPolicy {

    public void assertFinanceAccess() {
        if (SecurityUtils.isAdmin()
            || SecurityUtils.hasRole("biz_finance_accounting_staff")
            || SecurityUtils.hasRole("biz_finance_accounting_manager")) {
            return;
        }
        throw new AccessDeniedException("仅总部和财务部可访问利润、分红与核税数据");
    }

    /** 税额人工修正是独立高风险权限，不能由普通结算审核权限隐式获得。 */
    public void assertTaxAdjustmentAccess() {
        assertFinanceAccess();
        if (SecurityUtils.isAdmin() || SecurityUtils.hasPermi("dist:finance:tax:adjust")) {
            return;
        }
        throw new AccessDeniedException("当前账号没有税额人工修正权限");
    }
}
