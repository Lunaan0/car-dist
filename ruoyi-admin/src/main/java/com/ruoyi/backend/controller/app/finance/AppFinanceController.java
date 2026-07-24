package com.ruoyi.backend.controller.app.finance;

import com.ruoyi.backend.service.AppFinanceService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/**
 * 门店端财务中心接口。
 *
 * <p>按业务拆分为三个独立接口：核心数据、收益趋势、近期收益概览。
 * 所有接口均基于当前店长登录态，仅返回所属门店的财务数据。</p>
 */
@Tag(name = "门店端财务中心", description = "店长查看门店收益、佣金、结算等财务数据")
@RestController
@RequestMapping("/app/finance")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppFinanceController {

    private final AppFinanceService appFinanceService;

    @Operation(summary = "查询财务核心数据", description = "返回门店总收益（累计）、本月佣金（本月累计）、待结算金额、已结算金额四个核心指标。")
    @GetMapping("/core")
    public AjaxResult core() {
        return AjaxResult.success(appFinanceService.getCore(getRequiredDistUserId()));
    }

    @Operation(summary = "查询本月收益趋势", description = "返回本月每天的收益金额，按日期升序排列，用于折线图展示。")
    @GetMapping("/trend")
    public AjaxResult trend() {
        return AjaxResult.success(appFinanceService.getTrend(getRequiredDistUserId()));
    }

    @Operation(summary = "查询近期收益概览", description = "返回最近7天按日期和收益类型分组的收益汇总列表，按日期降序排列。")
    @GetMapping("/recent-income")
    public AjaxResult recentIncome() {
        return AjaxResult.success(appFinanceService.getRecentIncome(getRequiredDistUserId()));
    }
}
