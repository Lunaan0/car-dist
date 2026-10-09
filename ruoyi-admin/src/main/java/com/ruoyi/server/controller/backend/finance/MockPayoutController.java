package com.ruoyi.server.controller.backend.finance;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.server.provider.money.MoneyChannel.PayoutState;
import com.ruoyi.server.service.MockPayoutService;
import com.ruoyi.server.service.MoneyPayoutAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** 有财务权限且显式启用的测试控制，不能覆盖沙箱或正式渠道事实。 */
@RestController
@RequestMapping("/dist-finance-center/withdrawal")
@RequiredArgsConstructor
public class MockPayoutController {
    private final MockPayoutService mockPayouts;
    private final MoneyPayoutAdminService admin;

    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:pay')")
    @Log(title = "模拟出款结果", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/payout/mock-result")
    public AjaxResult result(@PathVariable Long id, @RequestBody ResultRequest request) {
        mockPayouts.simulate(id, request == null ? null : request.state(), SecurityUtils.getUsername());
        // Mock 事务先提交，再走正常查询/核销；核销失败保留模拟渠道终态供恢复。
        return AjaxResult.success(admin.refresh(id));
    }

    public record ResultRequest(PayoutState state) {}
}
