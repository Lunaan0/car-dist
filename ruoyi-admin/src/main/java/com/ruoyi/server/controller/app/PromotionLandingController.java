package com.ruoyi.server.controller.app;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.server.config.PromotionProperties;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.service.DistributorEligibilityService;
import com.ruoyi.server.service.IDistUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 公开推广落地页及推广码校验接口，不要求访客先登录。 */
@RestController
@RequiredArgsConstructor
public class PromotionLandingController {

    private final PromotionProperties promotionProperties;
    private final IDistUserService distUserService;
    private final DistributorEligibilityService distributorEligibilityService;

    @GetMapping(value = "/h5/promote", produces = "text/html;charset=UTF-8")
    public ResponseEntity<Resource> promotePage() {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
            .body(new ClassPathResource("static/h5/promote.html"));
    }

    @GetMapping("/h5/promote/config")
    public AjaxResult landingConfig() {
        return AjaxResult.success(Map.of("appDownloadUrl", promotionProperties.normalizedAppDownloadUrl()));
    }

    @GetMapping("/h5/promote/validate")
    public AjaxResult validatePromotionCode(@RequestParam String promotionCode) {
        String code = promotionCode == null ? "" : promotionCode.trim().toUpperCase();
        DistUser promoter = code.matches("[A-Z0-9_-]{4,32}")
            ? distUserService.getByPromotionCode(code) : null;
        boolean valid = promoter != null && distributorEligibilityService.canPromote(promoter);
        return AjaxResult.success(Map.of("valid", valid));
    }
}
