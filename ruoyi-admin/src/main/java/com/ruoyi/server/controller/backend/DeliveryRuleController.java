package com.ruoyi.server.controller.backend;

import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.server.service.IDeliveryRuleConfigService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dist/delivery-rule")
@RequiredArgsConstructor
public class DeliveryRuleController {

    private final IDeliveryRuleConfigService deliveryRuleConfigService;

    @PreAuthorize("@ss.hasPermi('dist:deliveryRule:query')")
    @GetMapping
    public Result<DeliveryRuleConfigDTO> getConfig() {
        return Result.success(deliveryRuleConfigService.getConfig());
    }

    @PreAuthorize("@ss.hasPermi('dist:deliveryRule:query')")
    @GetMapping("/owner-referral-reward")
    public Result<OwnerReferralRewardRuleVO> getOwnerReferralRewardRule() {
        return Result.success(deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule());
    }

    @PreAuthorize("@ss.hasPermi('dist:deliveryRule:edit')")
    @Log(title = "全网分佣规则统一配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> saveConfig(@Validated @RequestBody DeliveryRuleConfigDTO dto) {
        deliveryRuleConfigService.saveConfig(dto);
        return Result.success();
    }
}
