package com.ruoyi.server.provider.money;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties.MerchantProfile;
import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;

/** 微信 APP 收款及新商家转账（用户确认模式）；不使用旧批次转账接口。 */
@Component
@RequiredArgsConstructor
public class WechatMoneyChannel implements MoneyChannel {
    private static final ZoneId CHINA = ZoneId.of("Asia/Shanghai");
    private static final String TRANSFERS = "/v3/fund-app/mch-transfer/transfer-bills";
    private final MoneyConfigurationRegistry registry;
    private final WechatV3Client client;

    @Override public Provider provider() { return Provider.WECHAT; }

    @Override public PaymentLaunch createPayment(PaymentOrder order) {
        MerchantProfile p = registry.require(order.profileId(), provider());
        JSONObject body = json("appid", p.getAppId(), "mchid", p.getMerchantId(), "description", order.subject(),
            "out_trade_no", identifier(order.tradeNo()), "notify_url", https(p.getPaymentNotifyUrl()),
            "amount", json("total", positive(order.amountCents()), "currency", "CNY"));
        if (order.expiresAt() != null) body.put("time_expire", order.expiresAt().atZone(CHINA).toOffsetDateTime().toString());
        JSONObject result = client.request(order.profileId(), "POST", "/v3/pay/transactions/app", body);
        String prepayId = required(result, "prepay_id");
        String time = client.timestamp();
        String nonce = client.nonce();
        String signature = client.sign(order.profileId(), p.getAppId() + "\n" + time + "\n" + nonce + "\n" + prepayId + "\n");
        return new PaymentLaunch("wxpay", Map.of("appid", p.getAppId(), "partnerid", p.getMerchantId(),
            "prepayid", prepayId, "package", "Sign=WXPay", "noncestr", nonce, "timestamp", time, "sign", signature));
    }

    @Override public PaymentResult queryPayment(PaymentOrder order) {
        MerchantProfile p = registry.require(order.profileId(), provider());
        JSONObject result;
        try {
            result = client.request(order.profileId(), "GET", paymentPath(order.tradeNo()) + "?mchid=" + identifier(p.getMerchantId()), null);
        } catch (ChannelRejectedException ex) {
            if ("ORDER_NOT_EXIST".equals(ex.getErrorCode())) {
                return new PaymentResult(PaymentState.NOT_FOUND, order.tradeNo(), null, order.amountCents(), null);
            }
            throw ex;
        }
        equal(result, "appid", p.getAppId());
        equal(result, "mchid", p.getMerchantId());
        equal(result, "out_trade_no", order.tradeNo());
        JSONObject amount = result.getJSONObject("amount");
        equal(amount, "currency", "CNY");
        amount(amount, "total", order.amountCents());
        PaymentState state = switch (required(result, "trade_state")) {
            case "SUCCESS", "REFUND" -> PaymentState.PAID;
            case "NOTPAY", "USERPAYING", "ACCEPT" -> PaymentState.PENDING;
            case "CLOSED", "REVOKED", "PAYERROR" -> PaymentState.CLOSED;
            default -> PaymentState.UNKNOWN;
        };
        String channelNo = state == PaymentState.PAID ? required(result, "transaction_id") : result.getString("transaction_id");
        return new PaymentResult(state, order.tradeNo(), channelNo, order.amountCents(), time(result.getString("success_time")));
    }

    @Override public void closePayment(PaymentOrder order) {
        MerchantProfile p = registry.require(order.profileId(), provider());
        client.request(order.profileId(), "POST", paymentPath(order.tradeNo()) + "/close", json("mchid", p.getMerchantId()));
    }

    @Override public RefundResult refund(RefundOrder order) {
        MerchantProfile p = registry.require(order.profileId(), provider());
        if (positive(order.amountCents()) > positive(order.paidAmountCents())) throw new ServiceException("退款金额超过支付金额");
        JSONObject body = json("out_trade_no", identifier(order.tradeNo()), "out_refund_no", identifier(order.refundNo()),
            "reason", order.reason(), "notify_url", https(p.getRefundNotifyUrl()),
            "amount", json("refund", order.amountCents(), "total", order.paidAmountCents(), "currency", "CNY"));
        return refundResult(order, client.request(order.profileId(), "POST", "/v3/refund/domestic/refunds", body));
    }

    @Override public RefundResult queryRefund(RefundOrder order) {
        return refundResult(order, client.request(order.profileId(), "GET", "/v3/refund/domestic/refunds/" + identifier(order.refundNo()), null));
    }

    private RefundResult refundResult(RefundOrder order, JSONObject result) {
        equal(result, "out_trade_no", order.tradeNo());
        equal(result, "out_refund_no", order.refundNo());
        JSONObject money = result.getJSONObject("amount");
        amount(money, "refund", order.amountCents());
        amount(money, "total", order.paidAmountCents());
        equal(money, "currency", "CNY");
        RefundState state = switch (required(result, "status")) {
            case "SUCCESS" -> RefundState.SUCCESS;
            case "PROCESSING" -> RefundState.PROCESSING;
            case "CLOSED" -> RefundState.FAILED;
            // ABNORMAL 可能需要商户人工处理，不能视作资金已退回或自动发起另一笔退款。
            default -> RefundState.UNKNOWN;
        };
        return new RefundResult(state, required(result, "refund_id"), result.getString("status"));
    }

    @Override public PayoutResult transfer(PayoutOrder order) {
        MerchantProfile p = registry.require(order.profileId(), provider());
        if (p.getTransferSceneId() == null || p.getTransferSceneId().isBlank()
            || p.getTransferSceneReportInfos() == null || p.getTransferSceneReportInfos().isEmpty()) {
            throw new ServiceException("微信转账场景及报备信息未配置");
        }
        if (order.recipientName() == null || order.recipientName().isBlank()) throw new ServiceException("收款人实名未配置");
        if (order.recipientAccount() == null || order.recipientAccount().isBlank()) throw new ServiceException("微信收款身份未绑定");
        JSONArray scene = new JSONArray();
        p.getTransferSceneReportInfos().forEach((type, content) -> scene.add(json("info_type", type, "info_content", content)));
        JSONObject body = json("appid", p.getAppId(), "out_bill_no", transferIdentifier(order.requestNo()),
            "transfer_scene_id", p.getTransferSceneId(), "openid", order.recipientAccount(),
            "transfer_amount", positive(order.amountCents()), "user_name", client.encryptName(order.profileId(), order.recipientName()),
            "transfer_remark", order.remark(), "notify_url", https(p.getPayoutNotifyUrl()), "transfer_scene_report_infos", scene);
        // 已验签创建响应先交给持久化层，防止后续查单超时丢失确认参数。
        JSONObject created = client.request(order.profileId(), "POST", TRANSFERS, body);
        equal(created, "out_bill_no", order.requestNo());
        String billNo = required(created, "transfer_bill_no");
        // 创建响应缺少完整金额与身份；先保存待确认/处理中，最终到账必须经查单核验。
        String confirmation = created.getString("package_info");
        PayoutState state = "WAIT_USER_CONFIRM".equals(required(created, "state"))
            ? PayoutState.WAITING_USER_CONFIRM : PayoutState.PROCESSING;
        return new PayoutResult(state, billNo, state == PayoutState.WAITING_USER_CONFIRM ? confirmation : null, null, null);
    }

    @Override public PayoutResult queryTransfer(PayoutOrder order) {
        MerchantProfile p = registry.require(order.profileId(), provider());
        JSONObject result;
        try { result = client.request(order.profileId(), "GET", transferPath(order.requestNo()), null); }
        catch (ChannelRejectedException rejected) {
            if ("NOT_FOUND".equals(rejected.getErrorCode())) return new PayoutResult(PayoutState.NOT_FOUND, null, null, null, null);
            throw rejected;
        }
        equal(result, "mch_id", p.getMerchantId());
        equal(result, "out_bill_no", order.requestNo());
        equal(result, "appid", p.getAppId());
        if (result.getString("openid") != null) equal(result, "openid", order.recipientAccount());
        amount(result, "transfer_amount", order.amountCents());
        PayoutState state = switch (required(result, "state")) {
            case "SUCCESS" -> PayoutState.SUCCESS;
            case "WAIT_USER_CONFIRM" -> PayoutState.WAITING_USER_CONFIRM;
            case "ACCEPTED", "PROCESSING", "TRANSFERING", "CANCELING" -> PayoutState.PROCESSING;
            case "FAIL" -> PayoutState.FAILED;
            case "CANCELLED" -> PayoutState.CLOSED;
            default -> PayoutState.UNKNOWN;
        };
        // 不用本地倒计时认定关闭；是否解冻始终由渠道终态决定。
        return new PayoutResult(state, required(result, "transfer_bill_no"), null, null, result.getString("fail_reason"));
    }

    @Override public PayoutResult closeTransfer(PayoutOrder order) {
        client.request(order.profileId(), "POST", transferPath(order.requestNo()) + "/cancel", new JSONObject());
        return queryTransfer(order);
    }

    private String paymentPath(String tradeNo) { return "/v3/pay/transactions/out-trade-no/" + identifier(tradeNo); }
    private String transferPath(String requestNo) { return TRANSFERS + "/out-bill-no/" + transferIdentifier(requestNo); }
    private String transferIdentifier(String value) {
        if (value == null || !value.matches("[A-Za-z0-9]{1,32}")) throw new ServiceException("微信转账单号不合法");
        return value;
    }
    private String identifier(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_-]{1,64}")) throw new ServiceException("渠道交易标识不合法");
        return value;
    }
    private String https(String value) {
        try {
            java.net.URI uri = java.net.URI.create(value);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                && uri.getQuery() == null && uri.getFragment() == null) return value;
        } catch (RuntimeException ignored) { }
        throw new ServiceException("微信渠道 HTTPS 通知地址未配置");
    }
    private long positive(long value) {
        if (value <= 0 || value > Integer.MAX_VALUE) throw new ServiceException("微信渠道金额超出范围");
        return value;
    }
    private void equal(JSONObject result, String field, String expected) {
        if (expected == null || !expected.equals(required(result, field))) throw new ChannelUncertainException();
    }
    private void amount(JSONObject result, String field, long expected) {
        try {
            Object value = result.get(field);
            if (value == null || new java.math.BigDecimal(value.toString()).longValueExact() != expected) throw new ChannelUncertainException();
        } catch (RuntimeException ex) { throw new ChannelUncertainException(); }
    }
    private String required(JSONObject result, String field) {
        String value = result == null ? null : result.getString(field);
        if (value == null || value.isBlank()) throw new ChannelUncertainException();
        return value;
    }
    private LocalDateTime time(String value) {
        if (value == null || value.isBlank()) return null;
        try { return OffsetDateTime.parse(value).atZoneSameInstant(CHINA).toLocalDateTime(); }
        catch (RuntimeException ex) { throw new ChannelUncertainException(); }
    }
    private JSONObject json(Object... entries) {
        JSONObject object = new JSONObject();
        for (int i = 0; i < entries.length; i += 2) object.put((String) entries[i], entries[i + 1]);
        return object;
    }
}
