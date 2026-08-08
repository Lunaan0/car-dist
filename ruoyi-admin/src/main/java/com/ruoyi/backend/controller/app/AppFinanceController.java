package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.dto.AppFinanceDetailQueryDTO;
import com.ruoyi.backend.entity.dto.AppFinanceTrendQueryDTO;
import com.ruoyi.backend.entity.dto.AppUserBankCardBindDTO;
import com.ruoyi.backend.entity.dto.SalesmanWithdrawalCreateDTO;
import com.ruoyi.backend.entity.vo.AppFinanceLedgerVO;
import com.ruoyi.backend.service.AppFinanceService;
import com.ruoyi.backend.service.IDistUserBankCardService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final IDistUserBankCardService distUserBankCardService;

    @Operation(summary = "查询财务原始台账", description = "返回当前门店全部未冲正的原始财务台账记录，不做汇总和展示层加工。")
    @GetMapping("/core")
    public AjaxResult core() {
        List<AppFinanceLedgerVO> ledgers = appFinanceService.getCore(getRequiredDistUserId());
        return AjaxResult.success(ledgers);
    }

    @Operation(summary = "查询财务趋势原始台账", description = "按指定日期范围返回当前门店的原始财务台账记录，日期均不传时默认本月，按发生时间升序排列。")
    @GetMapping("/trend")
    public AjaxResult trend(@Valid AppFinanceTrendQueryDTO queryDTO) {
        List<AppFinanceLedgerVO> ledgers = appFinanceService.getTrend(getRequiredDistUserId(), queryDTO);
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

    @Operation(summary = "查询门店已绑定提现银行卡", description = "返回当前门店账号绑定的默认银行卡；未绑定时返回空数据。")
    @GetMapping("/withdrawal/bank-card")
    public AjaxResult getWithdrawalBankCard() {
        return AjaxResult.success(distUserBankCardService.getCurrentBankCard(getRequiredDistUserId()));
    }

    @Operation(summary = "绑定或更换门店提现银行卡", description = "只维护当前门店账号的提现银行卡资料，不创建提现申请、不调用支付渠道。")
    @PutMapping("/withdrawal/bank-card")
    public AjaxResult bindWithdrawalBankCard(@Valid @RequestBody AppUserBankCardBindDTO dto) {
        return AjaxResult.success(distUserBankCardService.bindCurrentBankCard(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "查询门店提现页面", description = "查询当前门店账号本人已结算且尚未提现的收益合计、提现门槛、绑定银行卡和在途提现状态。")
    @GetMapping("/withdrawal/overview")
    public AjaxResult getWithdrawalOverview() {
        return AjaxResult.success(appFinanceService.getWithdrawalOverview(getRequiredDistUserId()));
    }

    @Operation(summary = "提交门店提现申请", description = "将当前门店账号本人全部已结算且未提现的台账提交为一笔提现申请。")
    @PostMapping("/withdrawal")
    public AjaxResult createWithdrawal(@Valid @RequestBody SalesmanWithdrawalCreateDTO dto) {
        return AjaxResult.success(appFinanceService.createWithdrawal(getRequiredDistUserId(), dto));
    }
}
