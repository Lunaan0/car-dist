package com.ruoyi.backend.controller.dist.finance;

import com.ruoyi.backend.entity.dto.FreeCarRedemptionAuditDTO;
import com.ruoyi.backend.service.OwnerReferralProgramService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "免费全款车兑换", description = "后台审核并查看免费车交付记录")
@RestController
@RequestMapping("/dist-free-car-redemption")
@RequiredArgsConstructor
public class DistFreeCarRedemptionController {
    private final OwnerReferralProgramService programService;

    @PreAuthorize("@ss.hasPermi('dist:finance:list')")
    @GetMapping("/list")
    public AjaxResult list(@RequestParam(defaultValue = "1") Integer pageNum,
                           @RequestParam(defaultValue = "20") Integer pageSize,
                           @RequestParam(required = false) String status) {
        return AjaxResult.success(programService.listRedemptions(pageNum, pageSize, status));
    }

    @Log(title = "免费全款车兑换审核", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:finance:withdrawal:audit')")
    @Operation(summary = "审核通过或退回免费车兑换申请")
    @PostMapping("/{id}/audit")
    public AjaxResult audit(@PathVariable Long id,
                            @Valid @RequestBody FreeCarRedemptionAuditDTO dto) {
        programService.auditRedemption(id, dto);
        return AjaxResult.success();
    }
}
