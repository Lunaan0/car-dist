package com.ruoyi.server.controller.backend.finance;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.server.entity.dto.FinanceLedgerReverseDTO;
import com.ruoyi.server.entity.dto.FinanceAuditDTO;
import com.ruoyi.server.entity.dto.FinanceSettlementTaxReviewQueryDTO;
import com.ruoyi.server.entity.dto.FinanceSettlementTaxItemSaveDTO;
import com.ruoyi.server.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.server.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.server.entity.dto.FinanceWithdrawalQueryDTO;
import com.ruoyi.server.entity.dto.FinanceLedgerAdjustmentDTO;
import com.ruoyi.server.entity.dto.DividendBatchCreateDTO;
import com.ruoyi.server.entity.dto.DividendBatchSettleDTO;
import com.ruoyi.server.entity.dto.DividendBatchItemTaxAdjustDTO;
import com.ruoyi.server.entity.dto.FinanceReasonDTO;
import com.ruoyi.server.entity.dto.IncomeAllocationQueryDTO;
import com.ruoyi.server.entity.dto.ProfitItemQueryDTO;
import com.ruoyi.server.entity.dto.ProfitItemSaveDTO;
import com.ruoyi.server.entity.dto.TaxRuleSaveDTO;
import com.ruoyi.server.entity.dto.FixedNewCarCommissionRuleDTO;
import com.ruoyi.server.entity.dto.StoreSalesmanStoreUpdateDTO;
import com.ruoyi.server.entity.vo.FinanceOverviewVO;
import com.ruoyi.server.entity.vo.FinanceReconciliationVO;
import com.ruoyi.server.entity.vo.FinanceLedgerVO;
import com.ruoyi.server.entity.vo.FinanceLedgerSourceDetailVO;
import com.ruoyi.server.entity.vo.FinanceSettlementVO;
import com.ruoyi.server.entity.vo.FinanceWithdrawalVO;
import com.ruoyi.server.entity.vo.FinanceRecordResolutionVO;
import com.ruoyi.server.entity.vo.FinanceRecordDetailVO;
import com.ruoyi.server.entity.vo.FinanceSettlementTaxReviewVO;
import com.ruoyi.server.entity.vo.DividendBatchVO;
import com.ruoyi.server.entity.vo.IncomeAllocationVO;
import com.ruoyi.server.entity.vo.ProfitItemVO;
import com.ruoyi.server.entity.vo.VehicleProfitVO;
import com.ruoyi.server.entity.vo.ProfitStatisticsVO;
import com.ruoyi.server.entity.vo.StoreOrganizationVO;
import com.ruoyi.server.entity.vo.DistStoreOptionVO;
import com.ruoyi.server.entity.domain.DistTaxRule;
import com.ruoyi.server.service.IDistFinanceCenterService;
import com.ruoyi.server.service.MoneyPayoutAdminService;
import com.ruoyi.server.service.FinanceComplianceService;
import com.ruoyi.server.service.FixedNewCarCommissionRuleService;
import com.ruoyi.server.service.StoreOrganizationService;
import com.ruoyi.server.service.CommissionRecoveryService;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 财务部后台：现金台账、结算单、提现审核与权益台账入口。 */
@RestController
@RequestMapping("/dist-finance-center")
@RequiredArgsConstructor
public class DistFinanceCenterController {

    private final IDistFinanceCenterService financeCenterService;
    private final MoneyPayoutAdminService payoutAdminService;
    private final FinanceComplianceService financeComplianceService;
    private final FixedNewCarCommissionRuleService fixedNewCarCommissionRuleService;
    private final StoreOrganizationService storeOrganizationService;
    @Autowired
    private CommissionRecoveryService commissionRecoveryService;


    @PreAuthorize("@ss.hasPermi('dist:finance:recovery:list')")
    @GetMapping("/commission-recovery")
    public Result<Map<String, Object>> listCommissionRecoveries(
        @RequestParam(defaultValue = "1") Integer pageNum,
        @RequestParam(defaultValue = "20") Integer pageSize,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String walletType) {
        return Result.success(commissionRecoveryService.list(pageNum, pageSize, status, walletType));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:recovery:list')")
    @GetMapping("/commission-recovery/{id}")
    public Result<Map<String, Object>> getCommissionRecovery(@PathVariable Long id) {
        return Result.success(commissionRecoveryService.detail(id));
    }

    @Log(title = "佣金追偿审核", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:recovery:confirm')")
    @PostMapping("/commission-recovery/{id}/confirm")
    public Result<Void> confirmCommissionRecovery(@PathVariable Long id,
                                                   @Valid @RequestBody CommissionRecoveryConfirmDTO dto) {
        commissionRecoveryService.confirm(id, dto.amountCents(), dto.reason());
        return Result.success();
    }



    public record CommissionRecoveryConfirmDTO(Long amountCents, String reason) { }

    @PreAuthorize("@ss.hasPermi('dist:finance:commission-rule:query')")
    @GetMapping("/fixed-commission-rule")
    public Result<FixedNewCarCommissionRuleDTO> getFixedCommissionRule() {
        return Result.success(fixedNewCarCommissionRuleService.getRule());
    }

    @Log(title = "新车固定分佣规则", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:commission-rule:edit')")
    @PutMapping("/fixed-commission-rule")
    public Result<Void> saveFixedCommissionRule(@Valid @RequestBody FixedNewCarCommissionRuleDTO dto) {
        fixedNewCarCommissionRuleService.saveRule(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:store-org:list')")
    @PostMapping("/store-organization/list")
    public Result<IPage<StoreOrganizationVO>> listStoreOrganization(
        @RequestParam(required = false) Integer pageNum,
        @RequestParam(required = false) Integer pageSize) {
        return Result.success(storeOrganizationService.listOrganizations(pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:store-org:list')")
    @GetMapping("/store-organization/options")
    public Result<List<DistStoreOptionVO>> listStoreOrganizationOptions() {
        return Result.success(storeOrganizationService.listOrganizationOptions());
    }

    @Log(title = "业务员门店归属调整", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:store-org:edit')")
    @PutMapping("/store-organization/salesman/{userId}/store")
    public Result<Void> moveSalesmanStore(@PathVariable Long userId,
                                          @Valid @RequestBody StoreSalesmanStoreUpdateDTO dto) {
        storeOrganizationService.moveSalesman(userId, dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:profit:list')")
    @PostMapping("/profit/list")
    public Result<IPage<ProfitItemVO>> listProfit(@RequestBody(required = false) ProfitItemQueryDTO query) {
        return Result.success(financeComplianceService.listProfitItems(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:profit:list')")
    @GetMapping("/profit/statistics")
    public Result<ProfitStatisticsVO> profitStatistics(ProfitItemQueryDTO query) {
        return Result.success(financeComplianceService.getProfitStatistics(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:profit:list')")
    @GetMapping("/profit/vehicle/{orderId}")
    public Result<VehicleProfitVO> vehicleProfit(@PathVariable Long orderId) {
        return Result.success(financeComplianceService.getVehicleProfit(orderId));
    }

    @Log(title = "利润明细录入", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:profit:edit')")
    @PostMapping("/profit/item")
    public Result<Long> saveProfitItem(@Valid @RequestBody ProfitItemSaveDTO dto) {
        return Result.success(financeComplianceService.saveProfitItem(dto));
    }

    @Log(title = "利润明细确认", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:profit:edit')")
    @PostMapping("/profit/item/{id}/confirm")
    public Result<Void> confirmProfitItem(@PathVariable Long id, @Valid @RequestBody FinanceReasonDTO dto) {
        financeComplianceService.confirmProfitItem(id, dto.getReason());
        return Result.success();
    }

    @Log(title = "利润明细冲正", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:profit:reverse')")
    @PostMapping("/profit/item/{id}/reverse")
    public Result<Void> reverseProfitItem(@PathVariable Long id, @Valid @RequestBody FinanceReasonDTO dto) {
        financeComplianceService.reverseProfitItem(id, dto.getReason());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:allocation:list')")
    @PostMapping("/income-allocation/list")
    public Result<IPage<IncomeAllocationVO>> listAllocation(@RequestBody(required = false) IncomeAllocationQueryDTO query) {
        return Result.success(financeComplianceService.listAllocations(query));
    }

    @Log(title = "待生效收益归属重新校验", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:allocation:activate')")
    @PostMapping("/income-allocation/{allocationId}/activate")
    public Result<IncomeAllocationVO> activatePendingAllocation(@PathVariable Long allocationId) {
        return Result.success(financeComplianceService.activatePendingAllocation(allocationId));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:allocation:list')")
    @PostMapping("/income-allocation/statistics")
    public Result<Map<String, Long>> allocationStatistics(@RequestBody(required = false) IncomeAllocationQueryDTO query) {
        return Result.success(financeComplianceService.allocationStatistics(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:dividend:manage')")
    @GetMapping("/dividend-batch/preview")
    public Result<DividendBatchVO> previewDividend(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodMonth) {
        return Result.success(financeComplianceService.previewDividendBatch(periodMonth));
    }

    @Log(title = "创建月度分红批次", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:dividend:manage')")
    @PostMapping("/dividend-batch/create")
    public Result<Long> createDividend(@Valid @RequestBody DividendBatchCreateDTO dto) {
        return Result.success(financeComplianceService.createDividendBatch(dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:dividend:manage')")
    @GetMapping("/dividend-batch/list")
    public Result<IPage<DividendBatchVO>> listDividend(@RequestParam(required = false) Integer pageNum,
                                                        @RequestParam(required = false) Integer pageSize) {
        return Result.success(financeComplianceService.listDividendBatches(pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:dividend:manage')")
    @GetMapping("/dividend-batch/{id}")
    public Result<DividendBatchVO> dividendDetail(@PathVariable Long id) {
        return Result.success(financeComplianceService.getDividendBatch(id));
    }

    @Log(title = "月度分红税额修正", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:tax:adjust')")
    @PostMapping("/dividend-batch/item/{itemId}/tax-adjust")
    public Result<Void> adjustDividendItemTax(@PathVariable Long itemId,
                                               @Valid @RequestBody DividendBatchItemTaxAdjustDTO dto) {
        financeComplianceService.adjustDividendBatchItemTax(itemId, dto);
        return Result.success();
    }

    @Log(title = "月度分红异常归属排除", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:dividend:manage')")
    @PostMapping("/dividend-batch/allocation/{allocationId}/exclude")
    public Result<Void> excludeDividendAllocation(@PathVariable Long allocationId,
                                                   @Valid @RequestBody FinanceReasonDTO dto) {
        financeComplianceService.excludeDividendAllocation(allocationId, dto.getReason());
        return Result.success();
    }

    @Log(title = "月度分红封账入账", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:dividend:manage')")
    @PostMapping("/dividend-batch/{id}/settle")
    public Result<Void> settleDividend(@PathVariable Long id, @Valid @RequestBody DividendBatchSettleDTO dto) {
        financeComplianceService.settleDividendBatch(id, dto.getRemark());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:tax:list')")
    @GetMapping("/tax-rule")
    public Result<List<DistTaxRule>> listTaxRules() {
        return Result.success(financeComplianceService.listTaxRules());
    }

    @Log(title = "核税规则维护", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:tax:edit')")
    @PostMapping("/tax-rule")
    public Result<Long> saveTaxRule(@Valid @RequestBody TaxRuleSaveDTO dto) {
        return Result.success(financeComplianceService.saveTaxRule(dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:overview')")
    @GetMapping("/overview")
    public Result<FinanceOverviewVO> overview() {
        return Result.success(financeCenterService.getOverview());
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:overview')")
    @GetMapping("/reconciliation")
    public Result<FinanceReconciliationVO> reconciliation(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate beginDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return Result.success(financeCenterService.getReconciliation(beginDate, endDate));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:ledger:list')")
    @PostMapping("/ledger/list")
    public Result<IPage<FinanceLedgerVO>> listLedger(@RequestBody(required = false) FinanceLedgerQueryDTO query) {
        return Result.success(financeCenterService.listLedger(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:ledger:list')")
    @GetMapping("/ledger/{id}/source-detail")
    public Result<FinanceLedgerSourceDetailVO> ledgerSourceDetail(@PathVariable Long id) {
        return Result.success(financeCenterService.getLedgerSourceDetail(id));
    }

    @Log(title = "财务台账冲正", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:ledger:reverse')")
    @PostMapping("/ledger/{id}/reverse")
    public Result<Void> reverseLedger(@PathVariable Long id, @Valid @RequestBody FinanceLedgerReverseDTO dto) {
        financeCenterService.reverseLedger(id, dto);
        return Result.success();
    }

    @Log(title = "收益佣金人工调账", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:ledger:adjust')")
    @PostMapping("/ledger/adjustment")
    public Result<Long> createLedgerAdjustment(@Valid @RequestBody FinanceLedgerAdjustmentDTO dto) {
        return Result.success(financeCenterService.createLedgerAdjustment(dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:settlement:list')")
    @GetMapping("/settlement/list")
    public Result<IPage<FinanceSettlementVO>> listSettlement(@RequestParam(required = false) Integer pageNum,
                                                                 @RequestParam(required = false) Integer pageSize,
                                                                 @RequestParam(required = false) String ledgerType) {
        return Result.success(financeCenterService.listSettlement(pageNum, pageSize, ledgerType));
    }

    @Log(title = "财务结算单", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:settlement:add')")
    @PostMapping("/settlement")
    public Result<Long> createSettlement(@Valid @RequestBody FinanceSettlementCreateDTO dto) {
        return Result.success(financeCenterService.createSettlement(dto));
    }

    @Log(title = "幂等创建财务结算单", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:settlement:add')")
    @PostMapping("/settlement/ensure")
    public Result<FinanceRecordResolutionVO> ensureSettlement(@Valid @RequestBody FinanceSettlementCreateDTO dto) {
        return Result.success(financeCenterService.ensureSettlement(dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:settlement:list')")
    @GetMapping("/settlement/{id}")
    public Result<FinanceRecordDetailVO> settlementDetail(@PathVariable Long id) {
        return Result.success(financeCenterService.getSettlementDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:settlement:list')")
    @GetMapping("/settlement/{id}/tax-review")
    public Result<FinanceSettlementTaxReviewVO> settlementTaxReview(@PathVariable Long id,
                                                                     FinanceSettlementTaxReviewQueryDTO query) {
        return Result.success(financeCenterService.getSettlementTaxReview(id, query));
    }

    @Log(title = "结算单逐笔核税保存", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:settlement:audit')")
    @PostMapping("/settlement/{id}/tax-review/save")
    public Result<FinanceSettlementTaxReviewVO> saveSettlementTaxReview(@PathVariable Long id,
                                                                          @Valid @RequestBody FinanceSettlementTaxItemSaveDTO dto) {
        return Result.success(financeCenterService.saveSettlementTaxReview(id, dto));
    }

    @Log(title = "财务结算审核", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:settlement:audit')")
    @PostMapping("/settlement/{id}/audit")
    public Result<Void> auditSettlement(@PathVariable Long id, @Valid @RequestBody FinanceAuditDTO dto) {
        financeCenterService.auditSettlement(id, dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:list')")
    @GetMapping("/withdrawal/list")
    public Result<IPage<FinanceWithdrawalVO>> listWithdrawal(FinanceWithdrawalQueryDTO query) {
        return Result.success(financeCenterService.listWithdrawal(query));
    }

    @Log(title = "财务提现申请", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:add')")
    @PostMapping("/withdrawal")
    public Result<Long> createWithdrawal(@Valid @RequestBody FinanceWithdrawalCreateDTO dto) {
        return Result.success(financeCenterService.createWithdrawal(dto));
    }

    @Log(title = "幂等创建财务提现申请", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:add')")
    @PostMapping("/withdrawal/ensure")
    public Result<FinanceRecordResolutionVO> ensureWithdrawal(@Valid @RequestBody FinanceWithdrawalCreateDTO dto) {
        return Result.success(financeCenterService.ensureWithdrawal(dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:list')")
    @GetMapping("/withdrawal/{id}")
    public Result<FinanceRecordDetailVO> withdrawalDetail(@PathVariable Long id) {
        return Result.success(financeCenterService.getWithdrawalDetail(id));
    }

    /**
     * 审核人与付款人分别使用不同权限入口。Controller 层先完成权限隔离，
     * Service 层再限制可接受的动作，避免后续内部调用绕过 HTTP 权限边界。
     */
    @Log(title = "财务提现审核", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:audit')")
    @PostMapping("/withdrawal/{id}/audit")
    public Result<Void> auditWithdrawal(@PathVariable Long id, @Valid @RequestBody FinanceAuditDTO dto) {
        financeCenterService.auditWithdrawal(id, dto);
        return Result.success();
    }

    @Log(title = "财务提现付款", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:pay')")
    @PostMapping("/withdrawal/{id}/pay")
    public Result<Void> payWithdrawal(@PathVariable Long id, @Valid @RequestBody FinanceAuditDTO dto) {
        financeCenterService.payWithdrawal(id, dto);
        return Result.success();
    }

    @Log(title = "在线提现打款授权", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:pay')")
    @PostMapping("/withdrawal/{id}/payout/start")
    public Result<Void> startOnlinePayout(@PathVariable Long id) {
        financeCenterService.startOnlinePayout(id);
        return Result.success();
    }

    @Log(title = "在线提现撤销申请", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:pay')")
    @PostMapping("/withdrawal/{id}/payout/cancel")
    public Result<Void> cancelOnlinePayout(@PathVariable Long id) {
        financeCenterService.requestOnlinePayoutCancellation(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:list')")
    @GetMapping("/withdrawal/{id}/payout")
    public Result<MoneyPayoutAdminService.View> onlinePayout(@PathVariable Long id) {
        return Result.success(payoutAdminService.view(id));
    }

    @Log(title = "在线提现查询恢复", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:pay')")
    @PostMapping("/withdrawal/{id}/payout/refresh")
    public Result<MoneyPayoutAdminService.View> refreshOnlinePayout(@PathVariable Long id) {
        return Result.success(payoutAdminService.refresh(id));
    }

    @Log(title = "微信商家转账发起", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:wechat:start')")
    @PostMapping("/withdrawal/{id}/wechat/start")
    public Result<Void> startWechatTransfer(@PathVariable Long id) {
        financeCenterService.startWechatTransfer(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:wechat:query')")
    @PostMapping("/withdrawal/{id}/wechat/query")
    public Result<Void> queryWechatTransfer(@PathVariable Long id) {
        financeCenterService.queryWechatTransfer(id);
        return Result.success();
    }

    @Log(title = "微信商家转账关闭", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:wechat:close')")
    @PostMapping("/withdrawal/{id}/wechat/close")
    public Result<Void> closeWechatTransfer(@PathVariable Long id, @RequestBody(required = false) FinanceReasonDTO dto) {
        financeCenterService.closeWechatTransfer(id, dto == null ? null : dto.getReason());
        return Result.success();
    }
}
