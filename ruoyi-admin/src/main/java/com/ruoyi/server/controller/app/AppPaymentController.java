package com.ruoyi.server.controller.app;

import com.ruoyi.server.entity.dto.PaymentCreateDTO;
import com.ruoyi.server.entity.dto.PaymentRefundDTO;
import com.ruoyi.server.service.IUniversalPaymentService;
import com.ruoyi.server.provider.money.MoneyChannelRouter;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** App 统一支付入口，所有可支付订单通过业务类型和业务主键接入。 */
@Tag(name = "AppPayment", description = "App 统一支付接口")
@RestController
@RequestMapping({"/app/payments", "/pay"})
@RequiredArgsConstructor
public class AppPaymentController {
    private final IUniversalPaymentService paymentService;
    private final MoneyChannelRouter channelRouter;
    @org.springframework.beans.factory.annotation.Autowired
    private com.ruoyi.server.service.MoneyCarCancellationService carCancellations;

    @GetMapping("/channels")
    public AjaxResult channels() {
        getRequiredDistUserId();
        return AjaxResult.success(channelRouter.paymentCapabilities());
    }

    @GetMapping("/quote")
    public AjaxResult quote(@RequestParam String bizType, @RequestParam Long bizId) {
        return AjaxResult.success(paymentService.quote(getRequiredDistUserId(), bizType, bizId));
    }

    @GetMapping("/{tradeNo}")
    public AjaxResult transaction(@PathVariable String tradeNo) {
        return AjaxResult.success(paymentService.getTransaction(getRequiredDistUserId(), tradeNo));
    }

    @Operation(summary = "发起支付", description = "服务端按业务单据读取应付金额，客户端不得传入金额。")
    @PostMapping({"", "/create"})
    public AjaxResult create(@Valid @RequestBody PaymentCreateDTO dto) {
        return AjaxResult.success(paymentService.create(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "查询最新支付交易", description = "只允许付款人查询自己的业务单据交易。")
    @GetMapping
    public AjaxResult latest(@RequestParam String bizType, @RequestParam Long bizId) {
        return AjaxResult.success(paymentService.getLatest(getRequiredDistUserId(), bizType, bizId));
    }

    @Operation(summary = "模拟支付成功", description = "仅统一资金网关中 mode=MOCK 的交易可调用，用于本地联调。")
    @PostMapping("/{tradeNo}/mock-success")
    public AjaxResult confirmMock(@PathVariable String tradeNo) {
        paymentService.confirmMock(getRequiredDistUserId(), tradeNo);
        return AjaxResult.success();
    }

    @Operation(summary = "申请退款", description = "当前仅支持整单退款；订单能否退款由对应业务状态决定。")
    @PostMapping("/{tradeNo}/refund")
    public AjaxResult refund(@PathVariable String tradeNo, @Valid @RequestBody PaymentRefundDTO dto) {
        Long userId=getRequiredDistUserId();
        var transaction=paymentService.getTransaction(userId,tradeNo);
        if(java.util.Set.of("CAR_ORDER","CAR_DEPOSIT","CAR_FINAL_PAYMENT").contains(transaction.getBizType())) {
            // 购车付款入口统一取消整单，不能只退定金/尾款后留下可交付订单。
            if(!java.util.Objects.equals(dto.getAmountCents(),transaction.getAmountCents())) throw new com.ruoyi.common.exception.ServiceException("退款金额必须等于原付款金额");
            return AjaxResult.success(carCancellations.cancel(userId,transaction.getBizId(),dto.getReason()));
        }
        paymentService.refund(userId, tradeNo, dto);
        return AjaxResult.success();
    }
}
