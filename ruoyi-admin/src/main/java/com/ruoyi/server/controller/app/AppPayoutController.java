package com.ruoyi.server.controller.app;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.server.service.MoneyPayoutQueryService;
import com.ruoyi.server.service.MoneyPayoutCapabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

@RestController
@RequestMapping("/app/payouts")
@RequiredArgsConstructor
public class AppPayoutController {
    private final MoneyPayoutQueryService query;
    private final MoneyPayoutCapabilityService capabilities;
    @GetMapping("/capabilities")
    public AjaxResult capabilities() { return AjaxResult.success(capabilities.view(getRequiredDistUserId())); }
    @GetMapping("/withdrawals/{id}")
    public AjaxResult detail(@PathVariable Long id) { return AjaxResult.success(query.view(getRequiredDistUserId(), id)); }
    @PostMapping("/withdrawals/{id}/refresh")
    public AjaxResult refresh(@PathVariable Long id) { return AjaxResult.success(query.refresh(getRequiredDistUserId(), id)); }
}
