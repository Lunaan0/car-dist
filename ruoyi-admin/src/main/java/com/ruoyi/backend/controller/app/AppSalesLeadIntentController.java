package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.SalesLeadInterestCreateDTO;
import com.ruoyi.backend.service.SalesLeadService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 客户在 App 中选择门店后提交购车意向的接口。 */
@Tag(name = "AppSalesLeadIntent", description = "App 客户购车意向接口")
@RestController
@RequestMapping("/app/leads")
@RequiredArgsConstructor
public class AppSalesLeadIntentController {

    private final SalesLeadService salesLeadService;

    @Operation(summary = "提交门店购车意向", description = "客户选择门店后创建意向线索；负责人由服务端按客户推广关系和门店归属自动确定。")
    @PostMapping("/interest")
    public AjaxResult createInterest(@Valid @RequestBody SalesLeadInterestCreateDTO createDTO) {
        return AjaxResult.success(salesLeadService.createStoreInterest(getRequiredDistUserId(), createDTO));
    }
}
