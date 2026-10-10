package com.ruoyi.server.provider.money;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alipay.api.*;
import com.alipay.api.request.*;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/** 支付宝 App 收款与单笔商家转账；所有外部请求都使用持久化的商户单号。 */
@Component
@RequiredArgsConstructor
public class AlipayMoneyChannel implements MoneyChannel {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final MoneyConfigurationRegistry configurations;
    private final AlipaySdkClientFactory clients;
    private final MoneyChannelRequestLimiter limiter;

    @Override public Provider provider() { return Provider.ALIPAY; }

    @Override public PaymentLaunch createPayment(PaymentOrder order) {
        MerchantProfile p = configurations.require(order.profileId(), provider());
        AlipayTradeAppPayRequest request = new AlipayTradeAppPayRequest();
        Map<String, Object> biz = new LinkedHashMap<>();
        biz.put("out_trade_no", order.tradeNo());
        biz.put("total_amount", MoneyAmounts.yuan(order.amountCents()));
        biz.put("subject", order.subject());
        biz.put("product_code", "QUICK_MSECURITY_PAY");
        biz.put("seller_id", p.getMerchantId());
        biz.put("time_expire", TIME.format(order.expiresAt()));
        request.setBizContent(JSON.toJSONString(biz));
        request.setNotifyUrl(p.getPaymentNotifyUrl());
        try {
            String body = clients.get(order.profileId()).sdkExecute(request).getBody();
            if (body == null || body.isBlank()) throw new ChannelUncertainException();
            return new PaymentLaunch("alipay", body);
        } catch (AlipayApiException e) { throw new ChannelUncertainException(); }
    }

    @Override public PaymentResult queryPayment(PaymentOrder order) {
        AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
        request.setBizContent(JSON.toJSONString(Map.of("out_trade_no", order.tradeNo())));
        JSONObject data = invoke(order.profileId(), request);
        if ("ACQ.TRADE_NOT_EXIST".equals(data.getString("sub_code"))) {
            return new PaymentResult(PaymentState.NOT_FOUND, order.tradeNo(), null, 0, null);
        }
        requireSuccess(data);
        PaymentState state = switch (data.getString("trade_status") == null ? "" : data.getString("trade_status")) {
            case "TRADE_SUCCESS", "TRADE_FINISHED" -> PaymentState.PAID;
            case "TRADE_CLOSED" -> PaymentState.CLOSED;
            case "WAIT_BUYER_PAY" -> PaymentState.PENDING;
            default -> PaymentState.UNKNOWN;
        };
        long amount = MoneyAmounts.cents(data.getString("total_amount"));
        assertPaymentIdentity(order, data.getString("out_trade_no"), amount);
        return new PaymentResult(state, order.tradeNo(), data.getString("trade_no"), amount,
            time(data.getString("send_pay_date")));
    }

    @Override public void closePayment(PaymentOrder order) {
        AlipayTradeCloseRequest request = new AlipayTradeCloseRequest();
        request.setBizContent(JSON.toJSONString(Map.of("out_trade_no", order.tradeNo())));
        JSONObject data = invoke(order.profileId(), request);
        // 未见到已关闭的渠道事实不能释放本地唯一待支付键；不存在也须由编排层处理可重放的 App 订单串。
        requireSuccess(data);
    }

    @Override public RefundResult refund(RefundOrder order) {
        if (order.amountCents() <= 0 || order.amountCents() > order.paidAmountCents()) throw new IllegalArgumentException("退款金额无效");
        AlipayTradeRefundRequest request = new AlipayTradeRefundRequest();
        request.setBizContent(JSON.toJSONString(Map.of("out_trade_no", order.tradeNo(),
            "out_request_no", order.refundNo(), "refund_amount", MoneyAmounts.yuan(order.amountCents()),
            "refund_reason", order.reason())));
        requireSuccess(invoke(order.profileId(), request));
        // 同步响应可能是重复请求，统一查同一个退款号确认最终退款事实。
        return queryRefund(order);
    }

    @Override public RefundResult queryRefund(RefundOrder order) {
        AlipayTradeFastpayRefundQueryRequest request = new AlipayTradeFastpayRefundQueryRequest();
        request.setBizContent(JSON.toJSONString(Map.of("out_trade_no", order.tradeNo(), "out_request_no", order.refundNo())));
        JSONObject data = invoke(order.profileId(), request);
        requireSuccess(data);
        if ("REFUND_SUCCESS".equals(data.getString("refund_status"))) {
            if (!order.tradeNo().equals(data.getString("out_trade_no"))
                || !order.refundNo().equals(data.getString("out_request_no"))
                || MoneyAmounts.cents(data.getString("refund_amount")) != order.amountCents()) throw new ChannelUncertainException();
            return new RefundResult(RefundState.SUCCESS, data.getString("trade_no"), null);
        }
        return new RefundResult(RefundState.UNKNOWN, null, null);
    }

    @Override public PayoutResult transfer(PayoutOrder order) {
        MerchantProfile p = configurations.require(order.profileId(), provider());
        if (!AlipaySdkClientFactory.certificateMode(p)) throw new ServiceException("支付宝出款需使用证书模式");
        AlipayFundTransUniTransferRequest request = new AlipayFundTransUniTransferRequest();
        Map<String, Object> biz = new LinkedHashMap<>();
        biz.put("out_biz_no", order.requestNo());
        biz.put("trans_amount", MoneyAmounts.yuan(order.amountCents()));
        biz.put("product_code", "TRANS_ACCOUNT_NO_PWD");
        biz.put("biz_scene", "DIRECT_TRANSFER");
        biz.put("order_title", "收益提现");
        biz.put("remark", order.remark());
        biz.put("payee_info", Map.of("identity", order.recipientAccount(), "identity_type", "ALIPAY_LOGON_ID", "name", order.recipientName()));
        if (p.getTransferSceneName() != null && !p.getTransferSceneName().isBlank()) biz.put("transfer_scene_name", p.getTransferSceneName());
        if (!p.getTransferSceneReportInfos().isEmpty()) biz.put("transfer_scene_report_infos", p.getTransferSceneReportInfos().entrySet().stream()
            .map(e -> Map.of("info_type", e.getKey(), "info_content", e.getValue())).toList());
        request.setBizContent(JSON.toJSONString(biz));
        requireSuccess(invoke(order.profileId(), request));
        return queryTransfer(order);
    }

    @Override public PayoutResult queryTransfer(PayoutOrder order) {
        AlipayFundTransCommonQueryRequest request = new AlipayFundTransCommonQueryRequest();
        request.setBizContent(JSON.toJSONString(Map.of("out_biz_no", order.requestNo(), "product_code", "TRANS_ACCOUNT_NO_PWD", "biz_scene", "DIRECT_TRANSFER")));
        JSONObject data = invoke(order.profileId(), request);
        requireSuccess(data);
        if (!order.requestNo().equals(data.getString("out_biz_no"))) throw new ChannelUncertainException();
        // 查询回包未必包含完整收款账户；账户快照和金额由固定 out_biz_no 的首次提交保证不可变。
        if (data.getString("trans_amount") != null && MoneyAmounts.cents(data.getString("trans_amount")) != order.amountCents()) throw new ChannelUncertainException();
        PayoutState state = switch (data.getString("status") == null ? "" : data.getString("status")) {
            case "SUCCESS" -> PayoutState.SUCCESS;
            case "FAIL" -> PayoutState.FAILED;
            case "DEALING" -> PayoutState.PROCESSING;
            default -> PayoutState.UNKNOWN;
        };
        return new PayoutResult(state, data.getString("order_id"), null, null, data.getString("error_code"));
    }

    @Override public PayoutResult closeTransfer(PayoutOrder order) {
        throw new ServiceException("支付宝直接到账转账不支持通过撤销接口取消，请查询原单结果");
    }

    private <T extends AlipayResponse> JSONObject invoke(String profileId, AlipayRequest<T> request) {
        MerchantProfile profile = configurations.require(profileId, provider());
        try {
            AlipayClient client = clients.get(profileId);
            limiter.acquire(profile);
            T response = AlipaySdkClientFactory.certificateMode(profile) ? client.certificateExecute(request) : client.execute(request);
            JSONObject root = JSON.parseObject(response.getBody());
            JSONObject data = root.getJSONObject(request.getApiMethodName().replace('.', '_') + "_response");
            if (data == null) throw new ChannelUncertainException();
            return data;
        } catch (AlipayApiException | com.alibaba.fastjson2.JSONException e) { throw new ChannelUncertainException(); }
    }

    private void requireSuccess(JSONObject data) {
        if (!"10000".equals(data.getString("code"))) {
            if ("20000".equals(data.getString("code"))) throw new ChannelUncertainException();
            throw new ChannelRejectedException(data.getString("sub_code") == null ? data.getString("code") : data.getString("sub_code"));
        }
    }

    static void assertPaymentIdentity(PaymentOrder order, String tradeNo, long amount) {
        if (!order.tradeNo().equals(tradeNo) || order.amountCents() != amount) throw new ChannelUncertainException();
    }

    static LocalDateTime time(String value) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDateTime.parse(value, TIME); }
        catch (RuntimeException e) { throw new ChannelUncertainException(); }
    }
}
