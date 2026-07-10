package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AppOrder", description = "App 购车订单接口")
@RestController
@RequestMapping("/app/order")
@RequiredArgsConstructor
public class AppOrderController {

    private final ICarOrderService carOrderService;

    @Operation(summary = "查询订单还款详情", description = "返回当前 App 用户指定购车订单的还款汇总、还款进度和最近记录。")
    @GetMapping("/{orderId}/repayment-detail")
    public AjaxResult getRepaymentDetail(@PathVariable Long orderId) {
        Long distUserId = AppUserContext.getDistUserId();
        AppOrderRepaymentDetailVO detail = carOrderService.getRepaymentDetail(distUserId, orderId);
        return AjaxResult.success(detail);
    }
}
