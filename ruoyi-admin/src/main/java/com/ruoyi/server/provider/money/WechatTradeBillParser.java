package com.ruoyi.server.provider.money;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 解析微信 ALL 交易账单的 APP 收款和退款行；退款行只证明渠道已受理。 */
public final class WechatTradeBillParser {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private WechatTradeBillParser() { }

    public enum Kind { PAYMENT, REFUND }
    public record Row(Kind kind, LocalDateTime occurredAt, String merchantId, String appId,
                      String tradeNo, String channelTradeNo, String refundNo,
                      String channelRefundNo, long amountCents) { }

    public static List<Row> parse(String content, LocalDate date) {
        if (content == null || date == null) throw new ChannelUncertainException();
        String[] lines = content.replace("\uFEFF", "").split("\r?\n", -1);
        Map<String, Integer> header = null;
        List<Row> rows = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String line : lines) {
            if (line.isBlank()) continue;
            String[] fields = line.split(",", -1);
            if (header == null) {
                if (!"交易时间".equals(clean(fields[0]))) continue;
                header = new HashMap<>();
                for (int i = 0; i < fields.length; i++) {
                    if (header.put(clean(fields[i]), i) != null) throw new ChannelUncertainException();
                }
                for (String name : List.of("交易时间", "公众账号ID", "商户号", "微信订单号", "商户订单号",
                    "交易类型", "交易状态", "货币种类", "微信退款单号", "商户退款单号", "订单金额", "申请退款金额")) {
                    if (!header.containsKey(name)) throw new ChannelUncertainException();
                }
                continue;
            }
            if ("总交易单数".equals(clean(fields[0]))) break;
            if (fields.length != header.size()) throw new ChannelUncertainException();
            if (!"APP".equals(value(fields, header, "交易类型"))) continue;
            if (!"CNY".equals(value(fields, header, "货币种类"))) throw new ChannelUncertainException();
            LocalDateTime occurredAt;
            try { occurredAt = LocalDateTime.parse(value(fields, header, "交易时间"), TIME); }
            catch (RuntimeException ex) { throw new ChannelUncertainException(); }
            if (!date.equals(occurredAt.toLocalDate())) throw new ChannelUncertainException();
            String status = value(fields, header, "交易状态");
            Kind kind = switch (status) {
                case "SUCCESS" -> Kind.PAYMENT;
                case "REFUND" -> Kind.REFUND;
                default -> throw new ChannelUncertainException();
            };
            String tradeNo = required(value(fields, header, "商户订单号"));
            String refundNo = kind == Kind.REFUND ? required(value(fields, header, "商户退款单号")) : null;
            long amount = MoneyAmounts.cents(value(fields, header,
                kind == Kind.PAYMENT ? "订单金额" : "申请退款金额"));
            if (amount <= 0 || !seen.add(kind + ":" + (refundNo == null ? tradeNo : refundNo)))
                throw new ChannelUncertainException();
            rows.add(new Row(kind, occurredAt, required(value(fields, header, "商户号")),
                required(value(fields, header, "公众账号ID")), tradeNo,
                required(value(fields, header, "微信订单号")), refundNo,
                kind == Kind.REFUND ? required(value(fields, header, "微信退款单号")) : null, amount));
        }
        if (header == null) throw new ChannelUncertainException();
        return List.copyOf(rows);
    }

    private static String value(String[] fields, Map<String, Integer> header, String name) {
        return clean(fields[header.get(name)]);
    }

    private static String clean(String value) {
        String stripped = value.trim();
        return stripped.startsWith("`") ? stripped.substring(1) : stripped;
    }

    private static String required(String value) {
        if (value.isBlank() || "0".equals(value)) throw new ChannelUncertainException();
        return value;
    }
}
