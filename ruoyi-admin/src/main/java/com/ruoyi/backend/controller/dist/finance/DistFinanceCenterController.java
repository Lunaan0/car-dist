package com.ruoyi.backend.controller.dist.finance;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceLedgerReverseDTO;
import com.ruoyi.backend.entity.dto.FinanceAuditDTO;
import com.ruoyi.backend.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceLedgerAdjustmentDTO;
import com.ruoyi.backend.entity.vo.FinanceOverviewVO;
import com.ruoyi.backend.entity.vo.FinanceReconciliationVO;
import com.ruoyi.backend.entity.vo.FinanceLedgerVO;
import com.ruoyi.backend.entity.vo.FinanceSettlementVO;
import com.ruoyi.backend.entity.vo.FinanceWithdrawalVO;
import com.ruoyi.backend.service.IDistFinanceCenterService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/** 财务部后台：现金台账、结算单、提现审核与权益台账入口。 */
@RestController
@RequestMapping("/dist-finance-center")
@RequiredArgsConstructor
public class DistFinanceCenterController {

    private final IDistFinanceCenterService financeCenterService;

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
                                                                 @RequestParam(required = false) Integer pageSize) {
        return Result.success(financeCenterService.listSettlement(pageNum, pageSize));
    }

    @Log(title = "财务结算单", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:settlement:add')")
    @PostMapping("/settlement")
    public Result<Long> createSettlement(@Valid @RequestBody FinanceSettlementCreateDTO dto) {
        return Result.success(financeCenterService.createSettlement(dto));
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
}
