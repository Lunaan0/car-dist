package com.ruoyi.server.controller.backend;

import com.ruoyi.server.entity.dto.CarPaymentRefundDTO;
import com.ruoyi.server.entity.vo.CarPaymentVO;
import com.ruoyi.server.service.CarPaymentService;
import com.ruoyi.server.service.IOrderService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 购车订单支付接口。 */
@RestController
@RequestMapping("/order/{orderId}/payment")
@RequiredArgsConstructor
public class CarPaymentController {

    private final IOrderService orderService;
    private final CarPaymentService paymentService;

    @PreAuthorize("@ss.hasPermi('order:query')")
    @GetMapping
    public Result<CarPaymentVO> getLatestPayment(@PathVariable Long orderId) {
        // 接口权限决定能否查看支付流水，部门经办人范围不再裁剪只读查询。
        orderService.getAdminDetail(orderId);
        return Result.success(paymentService.getLatestPayment(orderId));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单发起支付", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<CarPaymentVO> createPayment(@PathVariable Long orderId) {
        orderService.getDetail(orderId);
        return Result.success(paymentService.createOrGetPendingPayment(orderId));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单模拟支付成功", businessType = BusinessType.UPDATE)
    @PostMapping("/mock-success")
    public Result<Void> confirmMockPayment(@PathVariable Long orderId) {
        orderService.getDetail(orderId);
        paymentService.confirmMockPayment(orderId);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单退款", businessType = BusinessType.UPDATE)
    @PostMapping("/refund")
    public Result<Void> refund(@PathVariable Long orderId, @Valid @RequestBody CarPaymentRefundDTO dto) {
        orderService.getDetail(orderId);
        paymentService.refund(orderId, dto);
        return Result.success();
    }
}
