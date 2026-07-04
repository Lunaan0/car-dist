package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.backend.service.AppOrderRepaymentService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AppOrder", description = "App order APIs")
@RestController
@RequestMapping("/app/order")
@RequiredArgsConstructor
public class AppOrderController {

    private final AppOrderRepaymentService appOrderRepaymentService;

    @Operation(summary = "Query monthly repayment detail", description = "Returns loan repayment summary, progress and recent records for the current App user.")
    @GetMapping("/{orderId}/repayment-detail")
    public AjaxResult getRepaymentDetail(@PathVariable Long orderId) {
        Long distUserId = AppUserContext.getDistUserId();
        AppOrderRepaymentDetailVO detail = appOrderRepaymentService.getRepaymentDetail(distUserId, orderId);
        return AjaxResult.success(detail);
    }
}
