package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.dto.AppFinanceDetailQueryDTO;
import com.ruoyi.backend.entity.vo.AppFinanceLedgerVO;
import com.ruoyi.backend.service.AppFinanceService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/**
 * 门店端财务中心接口。
 *
 * <p>本次按前端页面拆分保留四个路径，但接口返回值统一改为数据库中的原始财务台账记录，
 * 不再负责金额汇总、趋势聚合、日期文案或展示结构加工。</p>
 */
@Tag(name = "门店端财务中心", description = "店长查看门店财务原始台账数据")
@RestController
@RequestMapping("/app/finance")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppFinanceController {

    private final AppFinanceService appFinanceService;

    @Operation(summary = "查询财务原始台账", description = "返回当前门店全部未冲正的原始财务台账记录，不做汇总和展示层加工。")
    @GetMapping("/core")
    public AjaxResult core() {
        List<AppFinanceLedgerVO> ledgers = appFinanceService.getCore(getRequiredDistUserId());
        return AjaxResult.success(ledgers);
    }

    @Operation(summary = "查询本月原始台账", description = "返回当前门店本自然月内的原始财务台账记录，按发生时间升序排列，不做趋势聚合。")
    @GetMapping("/trend")
    public AjaxResult trend() {
        List<AppFinanceLedgerVO> ledgers = appFinanceService.getTrend(getRequiredDistUserId());
        return AjaxResult.success(ledgers);
    }

    @Operation(summary = "查询近七天原始台账", description = "返回当前门店最近七天的原始财务台账记录，按发生时间倒序排列，不做日期分组。")
    @GetMapping("/recent-income")
    public AjaxResult recentIncome() {
        List<AppFinanceLedgerVO> ledgers = appFinanceService.getRecentIncome(getRequiredDistUserId());
        return AjaxResult.success(ledgers);
    }

    @Operation(summary = "查询收益明细原始台账", description = "按前端筛选条件返回原始财务台账记录，只做查询条件过滤，不做字段改写或展示口径加工。")
    @GetMapping("/detail")
    public AjaxResult detail(@Valid AppFinanceDetailQueryDTO queryDTO) {
        List<AppFinanceLedgerVO> ledgers = appFinanceService.getDetail(getRequiredDistUserId(), queryDTO);
        return AjaxResult.success(ledgers);
    }

    @Log(title = "门店收益明细", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出收益明细报表", description = "按当前门店、页签、类型和月份筛选条件导出收益明细 Excel，导出范围与页面列表一致。")
    @GetMapping("/detail/export")
    public void exportDetail(@Valid AppFinanceDetailQueryDTO queryDTO, HttpServletResponse response) {
        List<DistFinanceLedger> exportRows = appFinanceService.listDetailExport(getRequiredDistUserId(), queryDTO);
        ExcelUtil<DistFinanceLedger> util = new ExcelUtil<>(DistFinanceLedger.class);
        util.exportExcel(response, exportRows, "门店收益明细");
    }
}
