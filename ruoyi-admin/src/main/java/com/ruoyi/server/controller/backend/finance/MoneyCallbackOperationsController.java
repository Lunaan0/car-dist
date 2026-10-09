package com.ruoyi.server.controller.backend.finance;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.server.entity.dto.MoneyCallbackQuery;
import com.ruoyi.server.service.MoneyCallbackOperationsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** 独立平台运维权限，不能因持有普通提现查询权限就访问全商户回调。 */
@RestController
@RequestMapping("/dist-finance-center/callbacks")
@RequiredArgsConstructor
public class MoneyCallbackOperationsController {
    private final MoneyCallbackOperationsService operations;
    @PreAuthorize("@ss.hasPermi('dist:finance:callback:list')")
    @GetMapping("/events") public AjaxResult events(MoneyCallbackQuery query) {return AjaxResult.success(operations.events(query));}
    @PreAuthorize("@ss.hasPermi('dist:finance:callback:list')")
    @GetMapping("/receipts") public AjaxResult receipts(MoneyCallbackQuery query) {return AjaxResult.success(operations.receipts(query));}
    @PreAuthorize("@ss.hasPermi('dist:finance:callback:list')")
    @GetMapping("/summary") public AjaxResult summary() {return AjaxResult.success(operations.summary());}
    @PreAuthorize("@ss.hasPermi('dist:finance:callback:list') and @ss.hasPermi('dist:finance:callback:retry')")
    @Log(title="资金通知重新排队",businessType=BusinessType.UPDATE,isSaveRequestData=false,isSaveResponseData=false)
    @PostMapping("/events/{id}/requeue") public AjaxResult requeue(@PathVariable Long id) {operations.requeue(id);return AjaxResult.success();}
}
