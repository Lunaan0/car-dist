package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.PaymentCreateDTO;
import com.ruoyi.backend.entity.dto.PaymentRefundDTO;
import com.ruoyi.backend.entity.vo.PaymentTransactionVO;
import com.ruoyi.backend.service.IUniversalPaymentService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** App 统一支付入口，所有可支付订单通过业务类型和业务主键接入。 */
@Tag(name = "AppPayment", description = "App 统一支付接口")
@RestController
@RequestMapping("/app/payments")
@RequiredArgsConstructor
public class AppPaymentController {
    private final IUniversalPaymentService paymentService;

    @Operation(summary = "发起支付", description = "服务端按业务单据读取应付金额，客户端不得传入金额。")
    @PostMapping
    public AjaxResult create(@Valid @RequestBody PaymentCreateDTO dto) {
        return AjaxResult.success(paymentService.create(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "查询最新支付交易", description = "只允许付款人查询自己的业务单据交易。")
    @GetMapping
    public AjaxResult latest(@RequestParam String bizType, @RequestParam Long bizId) {
        return AjaxResult.success(paymentService.getLatest(getRequiredDistUserId(), bizType, bizId));
    }

    @Operation(summary = "模拟微信支付成功", description = "仅 payment.environment=mock 的微信交易可调用，用于本地联调。")
    @PostMapping("/{tradeNo}/mock-success")
    public AjaxResult confirmMock(@PathVariable String tradeNo) {
        paymentService.confirmMock(getRequiredDistUserId(), tradeNo);
        return AjaxResult.success();
    }

    @Operation(summary = "申请退款", description = "当前仅支持整单退款；订单能否退款由对应业务状态决定。")
    @PostMapping("/{tradeNo}/refund")
    public AjaxResult refund(@PathVariable String tradeNo, @Valid @RequestBody PaymentRefundDTO dto) {
        paymentService.refund(getRequiredDistUserId(), tradeNo, dto);
        return AjaxResult.success();
    }
}
