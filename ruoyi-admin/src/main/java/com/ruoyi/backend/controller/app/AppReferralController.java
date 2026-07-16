package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.entity.vo.AppReferralManagerVO;
import com.ruoyi.backend.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.utils.AppControllerSupport;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AppReferral", description = "App 推广收益接口")
@RestController
@RequestMapping("/app/referral")
@RequiredArgsConstructor
public class AppReferralController extends AppControllerSupport {

    private final IDistReferralRewardService distReferralRewardService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;

    @Operation(summary = "查询车主转介绍奖励金额", description = "查询 App 端展示车主转介绍奖励时使用的有效金额；后台开关关闭时返回默认金额，开启时返回后台配置金额。")
    @GetMapping("/reward-rule")
    public AjaxResult getRewardRule() {
        OwnerReferralRewardRuleVO rewardRule = deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule();
        return AjaxResult.success(rewardRule);
    }

    @Operation(summary = "查询推广收益详情", description = "查询当前 App 用户的推广收益、奖励规则、推介记录和分享配置。")
    @GetMapping("/income")
    public AjaxResult getIncome() {
        Long distUserId = getRequiredDistUserId();
        AppReferralIncomeVO incomeInfo = distReferralRewardService.getIncomeInfo(distUserId);
        if (incomeInfo == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(incomeInfo);
    }

    @Operation(summary = "查询营销主管页面", description = "查询当前 App 用户营销主管页面的动态状态、团队概览和分支奖励。")
    @GetMapping("/manager")
    public AjaxResult getManager() {
        Long distUserId = getRequiredDistUserId();
        AppReferralManagerVO managerInfo = distReferralRewardService.getManagerInfo(distUserId);
        if (managerInfo == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(managerInfo);
    }
}
