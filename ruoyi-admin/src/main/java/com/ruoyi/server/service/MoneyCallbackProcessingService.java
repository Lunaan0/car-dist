package com.ruoyi.server.service;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.mapper.*;
import com.ruoyi.server.provider.money.MoneyChannelRouter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.Objects;
import java.util.Set;

/** 先提交租约，再查原资金单；本地核销完成才确认事件已处理。 */
@Service
@RequiredArgsConstructor
public class MoneyCallbackProcessingService {
    private final MoneyCallbackAuditService audit;
    private final PaymentTransactionMapper payments;
    private final PaymentRefundMapper refunds;
    private final PayoutTransactionMapper payouts;
    private final MoneyChannelRouter router;
    private final IUniversalPaymentService paymentService;
    private final MoneyPayoutReconcileService payoutService;

    public void process(Long id) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("通知查单必须在事务外执行");
        var claim = audit.claim(id);
        if (claim == null) return;
        String outcome;
        try {
            outcome = switch (String.valueOf(claim.event().getNotificationKind())) {
                case "PAYMENT" -> payment(claim.event());
                case "REFUND" -> refund(claim.event());
                case "PAYOUT" -> payout(claim.event());
                default -> throw new ServiceException("通知类型无效");
            };
        } catch (RuntimeException error) {
            audit.retry(claim, "QUERY_OR_SETTLEMENT_ERROR");
            return;
        }
        if (outcome == null) audit.retry(claim, "TARGET_PENDING");
        else audit.complete(claim, outcome);
    }

    private String payment(MoneyCallbackEvent event) {
        boundPayment(event, payments.selectById(event.getTargetId()), event.getTargetNo());
        paymentService.reconcilePayment(event.getTargetNo());
        PaymentTransaction payment = payments.selectById(event.getTargetId());
        boundPayment(event, payment, event.getTargetNo());
        return ("PAID".equals(payment.getStatus()) && Boolean.TRUE.equals(payment.getBusinessSettled()))
            || "CLOSED".equals(payment.getStatus()) || "REFUNDED".equals(payment.getStatus()) ? "PAYMENT_FINAL" : null;
    }
    private String refund(MoneyCallbackEvent event) {
        PaymentRefund refund = boundRefund(event);
        paymentService.reconcileRefund(refund.getId());
        refund = boundRefund(event);
        if ("FAILED".equals(refund.getStatus())) return "REFUND_FAILED";
        return "SUCCESS".equals(refund.getStatus()) && "REFUNDED".equals(payments.selectById(refund.getTransactionId()).getStatus())
            ? "REFUND_SUCCESS" : null;
    }
    private String payout(MoneyCallbackEvent event) {
        boundPayout(event);
        payoutService.reconcile(event.getTargetId());
        PayoutTransaction payout = boundPayout(event);
        return Set.of("SUCCESS", "FAILED", "CLOSED").contains(String.valueOf(payout.getStatus()))
            && Boolean.TRUE.equals(payout.getBusinessSettled()) ? "PAYOUT_FINAL" : null;
    }
    private PaymentRefund boundRefund(MoneyCallbackEvent event) {
        PaymentRefund refund = refunds.selectById(event.getTargetId());
        if (refund == null || !Objects.equals(refund.getRefundNo(), event.getTargetNo())) throw new ServiceException("退款通知原单不一致");
        PaymentTransaction parent = payments.selectById(refund.getTransactionId());
        boundPayment(event, parent, parent == null ? null : parent.getTradeNo());
        return refund;
    }
    private void boundPayment(MoneyCallbackEvent event, PaymentTransaction payment, String tradeNo) {
        if (payment == null || !Objects.equals(payment.getTradeNo(), tradeNo)
            || !Objects.equals(payment.getChannelProfileId(), event.getChannelProfileId())) throw new ServiceException("支付通知原单不一致");
        var profile = router.requireSnapshot(payment);
        if (!profile.getProvider().name().equals(event.getProvider()) || "mock".equals(payment.getPaymentEnvironment())) throw new ServiceException("支付通知渠道不一致");
    }
    private PayoutTransaction boundPayout(MoneyCallbackEvent event) {
        PayoutTransaction payout = payouts.selectById(event.getTargetId());
        if (payout == null || !Objects.equals(payout.getRequestNo(), event.getTargetNo())
            || !Objects.equals(payout.getChannelProfileId(), event.getChannelProfileId())
            || !Objects.equals(payout.getProvider(), event.getProvider()) || "mock".equals(payout.getPaymentEnvironment())) throw new ServiceException("出款通知原单不一致");
        router.requireSnapshot(payout);
        return payout;
    }
}
