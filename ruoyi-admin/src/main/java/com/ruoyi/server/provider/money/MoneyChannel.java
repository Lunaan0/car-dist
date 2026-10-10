package com.ruoyi.server.provider.money;

import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import java.time.LocalDateTime;

/** 渠道事实与业务状态分离；调用方必须先持久化请求号再调用可能产生外部资金副作用的方法。 */
public interface MoneyChannel {
    Provider provider();
    PaymentLaunch createPayment(PaymentOrder order);
    PaymentResult queryPayment(PaymentOrder order);
    void closePayment(PaymentOrder order);
    RefundResult refund(RefundOrder order);
    RefundResult queryRefund(RefundOrder order);
    PayoutResult transfer(PayoutOrder order);
    PayoutResult queryTransfer(PayoutOrder order);
    PayoutResult closeTransfer(PayoutOrder order);

    enum PaymentState { PENDING, PAID, CLOSED, NOT_FOUND, UNKNOWN }
    enum RefundState { PROCESSING, SUCCESS, FAILED, UNKNOWN }
    enum PayoutState { PROCESSING, WAITING_USER_CONFIRM, SUCCESS, FAILED, CLOSED, UNKNOWN, NOT_FOUND }

    record PaymentOrder(String profileId, String tradeNo, long amountCents, String subject, LocalDateTime expiresAt) { }
    record PaymentLaunch(String provider, Object orderInfo) { }
    record PaymentResult(PaymentState state, String tradeNo, String channelTradeNo, long amountCents, LocalDateTime paidAt) { }
    record RefundOrder(String profileId, String tradeNo, String refundNo, long amountCents, long paidAmountCents, String reason) { }
    record RefundResult(RefundState state, String channelRefundNo, String errorCode) { }
    record PayoutOrder(String profileId, String requestNo, long amountCents, String recipientAccount,
                       String recipientName, String remark) {
        @Override public String toString() { return "PayoutOrder[requestNo=" + requestNo + "]"; }
    }
    record PayoutResult(PayoutState state, String channelTransferNo, String confirmationInfo,
                        LocalDateTime expiresAt, String errorCode) {
        @Override public String toString() { return "PayoutResult[state=" + state + ", errorCode=" + errorCode + "]"; }
    }
}
