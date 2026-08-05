package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.FinanceCaseQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceCaseSaveDTO;
import com.ruoyi.backend.entity.dto.FinanceCaseTransitionDTO;
import com.ruoyi.backend.entity.dto.FinanceMaterialReviewDTO;
import com.ruoyi.backend.entity.dto.FinanceMaterialSupplementDTO;
import com.ruoyi.backend.entity.dto.FinanceRepaymentRegisterDTO;
import com.ruoyi.backend.entity.vo.FinanceCaseVO;
import com.ruoyi.backend.entity.vo.FinanceCaseOverviewVO;
import com.ruoyi.backend.entity.vo.FinanceLoanOrderOptionVO;
import com.ruoyi.backend.service.ICarFinanceService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 金融部办理贷款档案、资料核验、放款和还款台账的后台接口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-finance/case")
public class DistFinanceCaseController {
    private final ICarFinanceService carFinanceService;

    @PreAuthorize("@ss.hasPermi('dist:finance:list')")
    @GetMapping("/list")
    public Result<IPage<FinanceCaseVO>> list(FinanceCaseQueryDTO queryDTO) {
        return Result.success(carFinanceService.listCases(queryDTO));
    }

    /** 供金融部门首页展示当前人员可处理案件的待办和风险数量。 */
    @PreAuthorize("@ss.hasPermi('dist:finance:list')")
    @GetMapping("/overview")
    public Result<FinanceCaseOverviewVO> overview() {
        return Result.success(carFinanceService.getOverview());
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:query')")
    @GetMapping("/{id}")
    public Result<FinanceCaseVO> getInfo(@PathVariable Long id) {
        return Result.success(carFinanceService.getCase(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:add')")
    @GetMapping("/loan-order-options")
    public Result<List<FinanceLoanOrderOptionVO>> loanOrderOptions() {
        return Result.success(carFinanceService.listLoanOrderOptions());
    }

    @Log(title = "金融档案", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:add')")
    @PostMapping
    public Result<Long> save(@Valid @RequestBody FinanceCaseSaveDTO saveDTO) {
        return Result.success(carFinanceService.saveCase(saveDTO));
    }

    @Log(title = "金融状态流转", businessType = BusinessType.UPDATE)
    // 审批、放款等会改变客户授信结论，只允许金融主管执行；资料录入和月供登记仍由专员处理。
    @PreAuthorize("@ss.hasPermi('dist:finance:audit')")
    @PutMapping("/transition")
    public Result<Void> transition(@Valid @RequestBody FinanceCaseTransitionDTO transitionDTO) {
        carFinanceService.transition(transitionDTO);
        return Result.success();
    }

    @Log(title = "金融资料核验", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:edit')")
    @PutMapping("/material-review")
    public Result<Void> reviewMaterial(@Valid @RequestBody FinanceMaterialReviewDTO reviewDTO) {
        carFinanceService.reviewMaterial(reviewDTO);
        return Result.success();
    }

    @Log(title = "金融资料补件", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:finance:edit')")
    @PostMapping("/material-supplement")
    public Result<Void> supplementMaterial(@Valid @RequestBody FinanceMaterialSupplementDTO supplementDTO) {
        carFinanceService.supplementMaterial(supplementDTO);
        return Result.success();
    }

    @Log(title = "月供台账登记", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:edit')")
    @PutMapping("/repayment")
    public Result<Void> registerRepayment(@Valid @RequestBody FinanceRepaymentRegisterDTO registerDTO) {
        carFinanceService.registerRepayment(registerDTO);
        return Result.success();
    }
}
