package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.service.AppReferralIncomeService;
import com.ruoyi.common.core.domain.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * App 推广收益相关接口
 */
@RestController
@RequestMapping("/app/referral")
@RequiredArgsConstructor
public class AppReferralController {

    private final AppReferralIncomeService appReferralIncomeService;

    @GetMapping("/income")
    public AjaxResult getIncome() {
//        Long distUserId = AppUserContext.getDistUserId();
        Long distUserId = 8L;
        if (distUserId == null) {
            return AjaxResult.error("用户未登录");
        }
        AppReferralIncomeVO incomeInfo = appReferralIncomeService.getIncomeInfo(distUserId);
        if (incomeInfo == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(incomeInfo);
    }
}
