package com.ruoyi.server.controller.app;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.server.entity.dto.AlipayPayoutAccountBindDTO;
import com.ruoyi.server.service.PayoutAccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** 四端共用；只使用认证身份，禁止通过请求参数指定他人的账户。 */
@RestController
@RequestMapping("/app/payout-accounts")
@RequiredArgsConstructor
public class AppPayoutAccountController {
    private final PayoutAccountService accounts;

    @GetMapping("/alipay")
    public AjaxResult alipay() { return AjaxResult.success(accounts.currentAlipay(getRequiredDistUserId())); }

    @PostMapping("/sms-code")
    public AjaxResult smsCode() { accounts.sendBindingCode(getRequiredDistUserId()); return AjaxResult.success(); }

    @PutMapping("/alipay")
    public AjaxResult bindAlipay(@Valid @RequestBody AlipayPayoutAccountBindDTO dto) {
        return AjaxResult.success(accounts.bindAlipay(getRequiredDistUserId(), dto));
    }
}
