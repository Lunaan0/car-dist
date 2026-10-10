package com.ruoyi.server.provider.money;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 只生成对账差异，不以账单行改变收款、退款或订单终态。 */
public final class WechatTradeBillMatcher {
    private WechatTradeBillMatcher() { }

    public enum Issue {
        CHANNEL_ONLY_PAYMENT, LOCAL_ONLY_PAYMENT, PAYMENT_AMOUNT, PAYMENT_CHANNEL_NO,
        PAYMENT_NOT_PAID, PAYMENT_NOT_SETTLED, CHANNEL_ONLY_REFUND, REFUND_TRADE_NO,
        REFUND_AMOUNT, REFUND_CHANNEL_NO
    }
    public record PaymentFact(String tradeNo, String channelTradeNo, long amountCents,
                              String status, boolean businessSettled) { }
    public record RefundFact(String refundNo, String tradeNo, String channelRefundNo, long amountCents) { }
    public record Difference(Issue issue, String tradeNo, String refundNo, long billAmountCents, Long localAmountCents) { }

    public static List<Difference> compare(List<WechatTradeBillParser.Row> bill, String merchantId, String appId,
                                           Map<String, PaymentFact> payments, Map<String, RefundFact> refunds,
                                           Collection<PaymentFact> localPaidOnDate) {
        List<Difference> differences = new ArrayList<>();
        Set<String> billPayments = new HashSet<>();
        for (WechatTradeBillParser.Row row : bill) {
            if (!merchantId.equals(row.merchantId())) throw new ChannelUncertainException();
            if (!appId.equals(row.appId())) continue;
            if (row.kind() == WechatTradeBillParser.Kind.PAYMENT) {
                billPayments.add(row.tradeNo());
                PaymentFact local = payments.get(row.tradeNo());
                if (local == null) {
                    differences.add(new Difference(Issue.CHANNEL_ONLY_PAYMENT, row.tradeNo(), null, row.amountCents(), null));
                    continue;
                }
                if (local.amountCents() != row.amountCents())
                    differences.add(new Difference(Issue.PAYMENT_AMOUNT, row.tradeNo(), null, row.amountCents(), local.amountCents()));
                if (!Objects.equals(local.channelTradeNo(), row.channelTradeNo()))
                    differences.add(new Difference(Issue.PAYMENT_CHANNEL_NO, row.tradeNo(), null, row.amountCents(), local.amountCents()));
                if (!Set.of("PAID", "REFUNDING", "REFUNDED").contains(local.status()))
                    differences.add(new Difference(Issue.PAYMENT_NOT_PAID, row.tradeNo(), null, row.amountCents(), local.amountCents()));
                if (!local.businessSettled())
                    differences.add(new Difference(Issue.PAYMENT_NOT_SETTLED, row.tradeNo(), null, row.amountCents(), local.amountCents()));
            } else {
                RefundFact local = refunds.get(row.refundNo());
                if (local == null) {
                    differences.add(new Difference(Issue.CHANNEL_ONLY_REFUND, row.tradeNo(), row.refundNo(), row.amountCents(), null));
                    continue;
                }
                if (!row.tradeNo().equals(local.tradeNo()))
                    differences.add(new Difference(Issue.REFUND_TRADE_NO, row.tradeNo(), row.refundNo(), row.amountCents(), local.amountCents()));
                if (local.amountCents() != row.amountCents())
                    differences.add(new Difference(Issue.REFUND_AMOUNT, row.tradeNo(), row.refundNo(), row.amountCents(), local.amountCents()));
                if (!Objects.equals(local.channelRefundNo(), row.channelRefundNo()))
                    differences.add(new Difference(Issue.REFUND_CHANNEL_NO, row.tradeNo(), row.refundNo(), row.amountCents(), local.amountCents()));
            }
        }
        for (PaymentFact local : localPaidOnDate) {
            if (!billPayments.contains(local.tradeNo()))
                differences.add(new Difference(Issue.LOCAL_ONLY_PAYMENT, local.tradeNo(), null, 0, local.amountCents()));
        }
        return List.copyOf(differences);
    }
}
