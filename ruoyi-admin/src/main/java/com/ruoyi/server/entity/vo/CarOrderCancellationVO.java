package com.ruoyi.server.entity.vo;

import java.time.LocalDateTime;
import java.util.List;

/** 只返回本订单的退款进度，不向 App 暴露商户配置、账户或 SDK 参数。 */
public record CarOrderCancellationVO(Long cancellationId, Long orderId, String reason,
    String refundStatus, Long totalAmountCents, Long refundedAmountCents,
    LocalDateTime createTime, List<RefundItem> refunds) {
    public record RefundItem(String bizType, String tradeNo, String refundNo,
        Long amountCents, String status) { }
}
