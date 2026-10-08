package com.ruoyi.server.controller.app;

import com.ruoyi.server.entity.dto.AppFinanceDetailQueryDTO;
import com.ruoyi.server.entity.dto.AppFinanceTrendQueryDTO;
import com.ruoyi.server.entity.dto.AppMonthlyDividendWithdrawalCreateDTO;
import com.ruoyi.server.entity.dto.AppWithdrawalChannelDTO;
import com.ruoyi.server.entity.dto.AppMonthlyDividendQueryDTO;
import com.ruoyi.server.entity.dto.AppUserBankCardBindDTO;
import com.ruoyi.server.entity.vo.AppFinanceLedgerVO;
import com.ruoyi.server.entity.vo.AppFinanceDetailPageVO;
import com.ruoyi.server.entity.vo.AppFinanceDetailExportVO;
import com.ruoyi.server.entity.vo.AppFinanceCoreVO;
import com.ruoyi.server.entity.vo.AppFinanceWithdrawalHistoryPageVO;
import com.ruoyi.server.entity.vo.StoreRevenueTrendVO;
import com.ruoyi.server.service.AppFinanceService;
import com.ruoyi.server.service.AgentMonthlyDividendWithdrawalService;
import com.ruoyi.server.service.IDistUserBankCardService;
import com.ruoyi.server.service.FinanceComplianceService;
import com.ruoyi.server.service.IDistFinanceCenterService;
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
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/**
 * 门店端财务中心接口。
 *
 * <p>核心数据接口返回门店财务指标汇总；趋势、近期收益和明细接口返回受益人范围内的原始财务台账，
 * 由客户端按页面需要进行趋势绘制和文案展示。</p>
 */
@Tag(name = "门店端财务中心", description = "店长查看门店财务原始台账数据")
@RestController
@RequestMapping("/app/finance")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppFinanceController {

    private final AppFinanceService appFinanceService;
    private final AgentMonthlyDividendWithdrawalService agentMonthlyDividendWithdrawalService;
    private final IDistUserBankCardService distUserBankCardService;
    private final FinanceComplianceService financeComplianceService;
    private final IDistFinanceCenterService financeCenterService;
    private final com.ruoyi.server.service.TeamDividendService teamDividendService;

    @Operation(summary = "查询代理团队分红汇总", description = "按收益生效时间返回当前区域代理的团队经营、预计奖励、待结算和已结算汇总；可按自然日 beginDate、endDate 筛选。")
    @GetMapping("/team-dividend-summary")
    public AjaxResult teamDividendSummary(@Valid @ModelAttribute AppMonthlyDividendQueryDTO query) {
        return AjaxResult.success(teamDividendService.mySummary(getRequiredDistUserId(),
            query.getBeginDate(), query.getEndDate()));
    }

    @Operation(summary = "查询区域代理月度分红", description = "仅省、市、区县代理可查看本人已入账的月度税后分红汇总；可按自然日 beginDate、endDate 筛选实际入账时间，不返回订单号、订单金额或逐单分红明细。")
    @GetMapping("/monthly-dividends")
    public AjaxResult monthlyDividends(@Valid @ModelAttribute AppMonthlyDividendQueryDTO query) {
        return AjaxResult.success(financeComplianceService.listMyMonthlyDividends(
            getRequiredDistUserId(), query.getPageNum(), query.getPageSize(),
            query.getBeginDate(), query.getEndDate()));
    }

    @Operation(summary = "查询区域代理月度分红提现页面", description = "仅省、市、区县代理可查询月度税后分红的累计、可提现、在途、已提现金额及银行卡，不返回订单级台账。")
    @GetMapping("/monthly-dividend-withdrawal/overview")
    public AjaxResult monthlyDividendWithdrawalOverview() {
        return AjaxResult.success(agentMonthlyDividendWithdrawalService.getOverview(getRequiredDistUserId()));
    }

    @Operation(summary = "提交区域代理月度分红提现申请", description = "仅按服务端实时筛选的本人月度税后分红台账创建全部提现申请，不接收客户端金额或台账ID。")
    @PostMapping("/monthly-dividend-withdrawal")
    public AjaxResult createMonthlyDividendWithdrawal() {
        return AjaxResult.success(agentMonthlyDividendWithdrawalService.createWithdrawal(getRequiredDistUserId()));
    }

    @Operation(summary = "按金额提交区域代理月度分红提现", description = "仅省、市、区县代理可按输入金额申请提现；服务端按最早封账的 monthly_dividend 台账部分冻结，并限制一笔区域分红在途申请。")
    @PostMapping("/monthly-dividend-withdrawal/request")
    public AjaxResult createPartialMonthlyDividendWithdrawal(
        @Valid @RequestBody AppMonthlyDividendWithdrawalCreateDTO dto) {
        try {
            return AjaxResult.success(agentMonthlyDividendWithdrawalService.createPartialWithdrawal(
                getRequiredDistUserId(), dto));
        } catch (AgentMonthlyDividendWithdrawalService.BalanceChangedException changed) {
            return AjaxResult.error(changed.getMessage(),
                java.util.Map.of("availableCents", changed.getAvailableCents()));
        }
    }

    @Operation(summary = "分页查询区域分红提现记录", description = "按 all、processing、paid、failed 筛选；仅返回来源完全为本人 monthly_dividend 的提现单。")
    @GetMapping("/monthly-dividend-withdrawal/records")
    public AjaxResult monthlyDividendWithdrawalRecords(@RequestParam(defaultValue = "all") String status,
                                                        @RequestParam(defaultValue = "1") Integer pageNum,
                                                        @RequestParam(defaultValue = "20") Integer pageSize,
                                                        @RequestParam(required = false) Long withdrawalId) {
        return AjaxResult.success(agentMonthlyDividendWithdrawalService.listWithdrawalHistory(
            getRequiredDistUserId(), status, pageNum, pageSize, withdrawalId));
    }

    @Operation(summary = "查询本人逐单收益归属", description = "业务员和门店查询本人逐单收益及结算状态；区域代理不得通过本接口获取订单级分红。")
    @GetMapping("/income-allocations")
    public AjaxResult incomeAllocations(@RequestParam(required = false) Integer pageNum,
                                        @RequestParam(required = false) Integer pageSize) {
        return AjaxResult.success(financeComplianceService.listMyOrderAllocations(
            getRequiredDistUserId(), pageNum, pageSize));
    }

    @Operation(summary = "查询财务中心核心数据", description = "返回当前店长作为受益人的门店总收益、本月佣金、待结算金额和已结算金额，金额单位为分。")
    @GetMapping("/core")
    public AjaxResult core() {
        AppFinanceCoreVO core = appFinanceService.getCore(getRequiredDistUserId());
        return AjaxResult.success(core);
    }

    @Operation(summary = "查询门店订单实收趋势", description = "按指定日期范围返回当前门店每日订单实收快照，金额单位为分并包含当日支付笔数；同一订单的定金和尾款会分别计为一笔支付，空日期由客户端补齐为零。")
    @GetMapping("/trend")
    public AjaxResult trend(@Valid AppFinanceTrendQueryDTO queryDTO) {
        List<StoreRevenueTrendVO> trend = appFinanceService.getTrend(getRequiredDistUserId(), queryDTO);
        return AjaxResult.success(trend);
    }

    @Operation(summary = "查询近七天收益", description = "返回当前店长最近七天正向收益台账及尚未入账的订单收益归属，最多七条，按发生时间倒序排列。")
    @GetMapping("/recent-income")
    public AjaxResult recentIncome() {
        List<AppFinanceLedgerVO> ledgers = appFinanceService.getRecentIncome(getRequiredDistUserId());
        return AjaxResult.success(ledgers);
    }

    @Operation(summary = "分页查询收益明细", description = "按前端筛选条件分页返回已入账台账和待生效佣金归属，并返回同口径的收入、支出汇总。")
    @GetMapping("/detail")
    public AjaxResult detail(@Valid AppFinanceDetailQueryDTO queryDTO) {
        AppFinanceDetailPageVO page = appFinanceService.getDetail(getRequiredDistUserId(), queryDTO);
        return AjaxResult.success(page);
    }

    @Operation(summary = "查询收益记录详情", description = "按记录来源和主键返回当前门店账号可见的收益记录，用于收益详情页刷新和深链访问。")
    @GetMapping("/detail/item")
    public AjaxResult detailItem(@RequestParam String source, @RequestParam Long id) {
        return AjaxResult.success(appFinanceService.getDetailRecord(getRequiredDistUserId(), source, id));
    }

    @Log(title = "门店收益明细", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出收益明细报表", description = "按当前门店、页签、类型和月份筛选条件导出收益明细 Excel，导出范围与页面列表一致。")
    @GetMapping("/detail/export")
    public void exportDetail(@Valid AppFinanceDetailQueryDTO queryDTO, HttpServletResponse response) {
        List<AppFinanceDetailExportVO> exportRows = appFinanceService.listDetailExport(getRequiredDistUserId(), queryDTO);
        ExcelUtil<AppFinanceDetailExportVO> util = new ExcelUtil<>(AppFinanceDetailExportVO.class);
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

    @Operation(summary = "发送门店提现银行卡绑定验证码", description = "向当前店长账号已绑定的手机号发送敏感操作验证码；手机号由服务端读取，不接受客户端指定。")
    @PostMapping("/withdrawal/bank-card/sms-code")
    public AjaxResult sendWithdrawalBankCardSmsCode() {
        distUserBankCardService.sendBindingSmsCode(getRequiredDistUserId());
        return AjaxResult.success();
    }

    @Operation(summary = "查询门店提现页面", description = "查询当前门店账号本人已结算可提现金额、待财务结算金额、提现门槛、绑定银行卡、在途状态和最近申请单号。")
    @GetMapping("/withdrawal/overview")
    public AjaxResult getWithdrawalOverview() {
        return AjaxResult.success(appFinanceService.getWithdrawalOverview(getRequiredDistUserId()));
    }

    @Operation(summary = "提交门店全部提现申请", description = "按当前登录店长的实时可提现台账汇总金额创建申请，不接收客户端传入的金额、申请人或台账ID。")
    @PostMapping("/withdrawal")
    public AjaxResult createWithdrawal(@RequestBody(required = false) AppWithdrawalChannelDTO dto) {
        return AjaxResult.success(appFinanceService.createWithdrawal(getRequiredDistUserId(), dto == null ? null : dto.getPayoutChannel()));
    }

    @Operation(summary = "分页查询门店提现记录", description = "仅返回当前店长在当前门店统一佣金钱包的提现申请；支持全部、处理中、已到账和失败/取消状态筛选。")
    @GetMapping("/withdrawal/records")
    public AjaxResult withdrawalRecords(@RequestParam(defaultValue = "all") String status,
                                        @RequestParam(defaultValue = "1") Integer pageNum,
                                        @RequestParam(defaultValue = "20") Integer pageSize) {
        AppFinanceWithdrawalHistoryPageVO page = appFinanceService.listWithdrawalHistory(
            getRequiredDistUserId(), status, pageNum, pageSize);
        return AjaxResult.success(page);
    }

    @Operation(summary = "获取微信确认收款信息", description = "仅当前申请人可读取本人处于等待确认状态的微信出款信息；原生 App 未验证官方确认入口时不会返回可用确认参数。")
    @GetMapping("/withdrawal/{id}/wechat-confirmation")
    public AjaxResult wechatConfirmation(@PathVariable Long id) {
        return AjaxResult.success(financeCenterService.getWechatConfirmation(id, getRequiredDistUserId()));
    }

    @Operation(summary = "刷新微信转账到账状态", description = "仅当前申请人可主动查询本人微信提现的官方状态，查询结果不会由客户端直接写入。")
    @PostMapping("/withdrawal/{id}/wechat-refresh")
    public AjaxResult refreshWechatTransfer(@PathVariable Long id) {
        return AjaxResult.success(financeCenterService.refreshWechatTransfer(id, getRequiredDistUserId()));
    }
}
