package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.RepaymentRecipientUpdateDTO;
import com.ruoyi.backend.entity.dto.RepaymentReminderActionDTO;
import com.ruoyi.backend.entity.dto.RepaymentReminderQueryDTO;
import com.ruoyi.backend.entity.vo.RepaymentNotificationLogVO;
import com.ruoyi.backend.entity.vo.RepaymentReminderVO;
import com.ruoyi.backend.service.RepaymentReminderService;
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

/** 金融部人工还款逾期维护接口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-finance/repayment-reminder")
public class RepaymentReminderController {
    private final RepaymentReminderService repaymentReminderService;

    @PreAuthorize("@ss.hasPermi('dist:repaymentReminder:list')")
    @GetMapping("/list")
    public Result<IPage<RepaymentReminderVO>> list(@Valid RepaymentReminderQueryDTO query) {
        return Result.success(repaymentReminderService.list(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:repaymentReminder:list')")
    @GetMapping("/orders/{financeCaseId}/periods")
    public Result<List<RepaymentReminderVO>> orderPeriods(@PathVariable Long financeCaseId) {
        return Result.success(repaymentReminderService.orderPeriods(financeCaseId));
    }

    @Log(title = "还款对象维护", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:repaymentReminder:policy')")
    @PutMapping("/orders/{financeCaseId}/recipient")
    public Result<Void> updateRecipient(@PathVariable Long financeCaseId,
                                        @Valid @RequestBody RepaymentRecipientUpdateDTO dto) {
        repaymentReminderService.updateRecipient(financeCaseId, dto);
        return Result.success();
    }

    @Log(title = "人工标记月供逾期", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:repaymentReminder:overdue')")
    @PutMapping("/{recordId}/overdue")
    public Result<RepaymentReminderVO> markOverdue(@PathVariable Long recordId,
                                                   @Valid @RequestBody RepaymentReminderActionDTO dto) {
        return Result.success(repaymentReminderService.markOverdue(recordId, dto));
    }

    @Log(title = "解除月供逾期", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:repaymentReminder:overdue')")
    @PutMapping("/{recordId}/overdue/cancel")
    public Result<RepaymentReminderVO> cancelOverdue(@PathVariable Long recordId,
                                                     @Valid @RequestBody RepaymentReminderActionDTO dto) {
        return Result.success(repaymentReminderService.cancelOverdue(recordId, dto));
    }

    @Log(title = "再次发送月供逾期提醒", businessType = BusinessType.OTHER)
    @PreAuthorize("@ss.hasPermi('dist:repaymentReminder:remind')")
    @PostMapping("/{recordId}/notifications")
    public Result<RepaymentReminderVO> remindAgain(@PathVariable Long recordId,
                                                   @Valid @RequestBody RepaymentReminderActionDTO dto) {
        return Result.success(repaymentReminderService.remindAgain(recordId, dto));
    }

    @Log(title = "发送月供到期提醒", businessType = BusinessType.OTHER)
    @PreAuthorize("@ss.hasPermi('dist:repaymentReminder:remind')")
    @PostMapping("/{recordId}/due-notifications")
    public Result<RepaymentReminderVO> remindBeforeDue(@PathVariable Long recordId,
                                                        @Valid @RequestBody RepaymentReminderActionDTO dto) {
        return Result.success(repaymentReminderService.remindBeforeDue(recordId, dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:repaymentReminder:query')")
    @GetMapping("/{recordId}/notifications")
    public Result<List<RepaymentNotificationLogVO>> notifications(@PathVariable Long recordId) {
        return Result.success(repaymentReminderService.notifications(recordId));
    }
}
