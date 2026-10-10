package com.ruoyi.server.provider.money;

import com.alibaba.fastjson2.JSONObject;
import com.alipay.api.internal.util.AlipaySignature;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.config.MoneyGatewayProperties.*;
import com.ruoyi.server.entity.domain.PaymentRefund;
import com.ruoyi.server.entity.domain.PaymentTransaction;
import com.ruoyi.server.mapper.PaymentRefundMapper;
import com.ruoyi.server.mapper.PaymentTransactionMapper;
import com.ruoyi.server.entity.domain.PayoutTransaction;
import com.ruoyi.server.mapper.PayoutTransactionMapper;
import com.ruoyi.server.service.PayoutAccountCrypto;
import com.ruoyi.server.service.MoneyPayoutExecutionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import static com.ruoyi.server.provider.money.MoneyNotificationException.Code.*;

/** 通知只用于唤醒原单查单；即使已验签，也必须核对本地商户、订单和金额快照。 */
@Component
@RequiredArgsConstructor
public class MoneyNotificationVerifier {
    private final MoneyConfigurationRegistry registry;
    private final MoneyChannelRouter router;
    private final WechatV3Client wechat;
    private final PaymentTransactionMapper transactions;
    private final PaymentRefundMapper refunds;
    private final PayoutTransactionMapper payouts;
    private final PayoutAccountCrypto crypto;

    public enum Kind { PAYMENT, REFUND, PAYOUT }
    public record Verified(Provider provider, Kind kind, String profileId, String eventKey, String payloadDigest,
                           Long targetId, String targetNo, String eventType) {}

    public String alipayPayment(String profileId, Map<String, String> parameters) {
        return alipay(profileId, parameters).targetNo();
    }

    public Verified alipay(String profileId, Map<String, String> parameters) {
        MerchantProfile profile = registry.require(profileId, Provider.ALIPAY);
        if (profile.getMode() == Mode.MOCK || !"RSA2".equals(parameters.get("sign_type"))) throw failure(SIGNATURE_INVALID);
        try {
            boolean valid = AlipaySdkClientFactory.certificateMode(profile)
                ? AlipaySignature.rsaCertCheckV1(parameters, profile.getPlatformCertPath(), "UTF-8", "RSA2")
                : AlipaySignature.rsaCheckV1(parameters, AlipaySdkClientFactory.readKey(profile.getPlatformPublicKeyPath()), "UTF-8", "RSA2");
            if (!valid) throw failure(SIGNATURE_INVALID);
        } catch (Exception ex) { throw failure(SIGNATURE_INVALID); }
        PaymentTransaction transaction = transaction(profileId, parameters.get("out_trade_no"));
        equal(profile.getAppId(), parameters.get("app_id"));
        equal(profile.getMerchantId(), parameters.get("seller_id"));
        if (MoneyAmounts.cents(parameters.get("total_amount")) != transaction.getAmountCents()) throw failure(AMOUNT_MISMATCH);
        String status = required(parameters.get("trade_status"));
        if (!Set.of("TRADE_SUCCESS", "TRADE_FINISHED", "TRADE_CLOSED", "WAIT_BUYER_PAY").contains(status)) throw failure(EVENT_INVALID);
        String channelNo = required(parameters.get("trade_no")); known(transaction.getChannelTradeNo(), channelNo);
        return verified(Provider.ALIPAY, Kind.PAYMENT, profileId, required(parameters.get("notify_id")), transaction.getId(),
            transaction.getTradeNo(), status, transaction.getAmountCents(), channelNo, profile.getMerchantId(), profile.getAppId());
    }

    public String wechatPayment(String profileId, Map<String, String> headers, String rawBody) {
        return wechatPaymentEvent(profileId, headers, rawBody).targetNo();
    }

    public Verified wechatPaymentEvent(String profileId, Map<String, String> headers, String rawBody) {
        JSONObject event = decrypted(profileId, headers, rawBody);
        JSONObject envelope = envelope(rawBody, Set.of("TRANSACTION.SUCCESS"));
        MerchantProfile profile = registry.require(profileId, Provider.WECHAT);
        PaymentTransaction transaction = transaction(profileId, event.getString("out_trade_no"));
        equal(profile.getAppId(), event.getString("appid"));
        equal(profile.getMerchantId(), event.getString("mchid"));
        JSONObject amount = event.getJSONObject("amount");
        amount(amount, "total", transaction.getAmountCents()); equal("CNY", amount.getString("currency"));
        equal("APP", event.getString("trade_type")); equal("SUCCESS", event.getString("trade_state"));
        String channelNo = required(event.getString("transaction_id")); known(transaction.getChannelTradeNo(), channelNo);
        return verified(Provider.WECHAT, Kind.PAYMENT, profileId, envelope.getString("id"), transaction.getId(), transaction.getTradeNo(),
            envelope.getString("event_type"), transaction.getAmountCents(), channelNo, profile.getMerchantId(), profile.getAppId());
    }

    public Long wechatRefund(String profileId, Map<String, String> headers, String rawBody) {
        return wechatRefundEvent(profileId, headers, rawBody).targetId();
    }

    public Verified wechatRefundEvent(String profileId, Map<String, String> headers, String rawBody) {
        JSONObject event = decrypted(profileId, headers, rawBody);
        JSONObject envelope = envelope(rawBody, Set.of("REFUND.SUCCESS", "REFUND.ABNORMAL", "REFUND.CLOSED"));
        MerchantProfile profile = registry.require(profileId, Provider.WECHAT);
        equal(profile.getMerchantId(), event.getString("mchid"));
        PaymentTransaction transaction = transaction(profileId, event.getString("out_trade_no"));
        PaymentRefund refund = refunds.selectOne(new LambdaQueryWrapper<PaymentRefund>()
            .eq(PaymentRefund::getRefundNo, event.getString("out_refund_no"))
            .eq(PaymentRefund::getTransactionId, transaction.getId()).last("LIMIT 1"));
        if (refund == null) throw failure(TARGET_NOT_FOUND);
        amount(event.getJSONObject("amount"), "refund", refund.getAmountCents());
        amount(event.getJSONObject("amount"), "total", transaction.getAmountCents());
        String channelNo = required(event.getString("refund_id")); known(refund.getChannelRefundNo(), channelNo);
        String status = required(event.getString("refund_status")); equal(envelope.getString("event_type"), "REFUND." + status);
        return verified(Provider.WECHAT, Kind.REFUND, profileId, envelope.getString("id"), refund.getId(), refund.getRefundNo(),
            envelope.getString("event_type"), refund.getAmountCents(), transaction.getTradeNo(), channelNo, profile.getMerchantId());
    }

    public Verified wechatPayoutEvent(String profileId, Map<String, String> headers, String rawBody) {
        JSONObject event = decrypted(profileId, headers, rawBody);
        JSONObject envelope = envelope(rawBody, Set.of("MCHTRANSFER.BILL.FINISHED"));
        MerchantProfile profile = registry.require(profileId, Provider.WECHAT);
        String requestNo = required(event.getString("out_bill_no"));
        PayoutTransaction payout = payouts.selectOne(new LambdaQueryWrapper<PayoutTransaction>()
            .eq(PayoutTransaction::getRequestNo, requestNo).eq(PayoutTransaction::getChannelProfileId, profileId).last("LIMIT 1"));
        if (payout == null || !"WECHAT".equals(payout.getProvider()) || !"wechat_prod".equals(payout.getPaymentEnvironment())) throw failure(TARGET_NOT_FOUND);
        router.requireSnapshot(payout); equal(profile.getMerchantId(), event.getString("mch_id"));
        amount(event, "transfer_amount", payout.getAmountCents());
        equal(crypto.decrypt(payout.getRecipientAccountCiphertext(), MoneyPayoutExecutionService.context(payout, "account")), event.getString("openid"));
        String channelNo = required(event.getString("transfer_bill_no")); known(payout.getChannelTransferNo(), channelNo);
        String status = required(event.getString("state"));
        if (!Set.of("SUCCESS", "FAIL", "CANCELLED").contains(status) || payout.getFirstAttemptAt() == null
            || payout.getAuthorizedAt() == null || payout.getAuthorizedBy() == null || payout.getAuthorizedBy().isBlank()) throw failure(EVENT_INVALID);
        return verified(Provider.WECHAT, Kind.PAYOUT, profileId, envelope.getString("id"), payout.getId(), payout.getRequestNo(),
            envelope.getString("event_type"), payout.getAmountCents(), channelNo, profile.getMerchantId(), status, event.getString("openid"));
    }

    private PaymentTransaction transaction(String profileId, String tradeNo) {
        if (tradeNo == null || tradeNo.isBlank()) throw failure(TARGET_NOT_FOUND);
        PaymentTransaction transaction = transactions.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getTradeNo, tradeNo).eq(PaymentTransaction::getChannelProfileId, profileId).last("LIMIT 1"));
        if (transaction == null) throw failure(TARGET_NOT_FOUND);
        router.requireSnapshot(transaction);
        return transaction;
    }
    private void equal(String expected, String actual) {
        if (expected == null || !Objects.equals(expected, actual)) throw failure(IDENTITY_MISMATCH);
    }
    private JSONObject decrypted(String profileId, Map<String, String> headers, String body) {
        try { return wechat.decryptNotification(profileId, headers, body); }
        catch (ChannelUncertainException error) { throw failure(SIGNATURE_INVALID); }
    }
    private JSONObject envelope(String body, Set<String> types) {
        try {
            JSONObject envelope = JSONObject.parseObject(body); required(envelope.getString("id"));
            if (!"encrypt-resource".equals(envelope.getString("resource_type")) || !types.contains(envelope.getString("event_type"))) throw failure(EVENT_INVALID);
            return envelope;
        } catch (RuntimeException error) { throw failure(EVENT_INVALID); }
    }
    private Verified verified(Provider provider, Kind kind, String profile, String externalId, Long targetId, String targetNo, String type, Object... facts) {
        if (targetId == null || targetId <= 0 || targetNo == null || !targetNo.matches("[A-Za-z0-9_-]{1,64}")) throw failure(TARGET_NOT_FOUND);
        return new Verified(provider, kind, profile, MoneyNotificationDigests.parts(provider, kind, profile, externalId),
            MoneyNotificationDigests.parts(kind, targetId, targetNo, type, MoneyNotificationDigests.parts(facts)), targetId, targetNo, type);
    }
    private String required(String value) {
        if (value == null || value.isBlank() || value.length() > 256) throw failure(EVENT_INVALID);
        return value;
    }
    private void known(String expected, String actual) { if (expected != null) equal(expected, actual); }
    private void amount(JSONObject value, String field, Long expected) {
        try {
            if (value == null || expected == null || expected <= 0 || value.get(field) == null
                || new java.math.BigDecimal(value.get(field).toString()).longValueExact() != expected) throw failure(AMOUNT_MISMATCH);
        } catch (RuntimeException error) { throw failure(AMOUNT_MISMATCH); }
    }
    private MoneyNotificationException failure(MoneyNotificationException.Code code) { return new MoneyNotificationException(code); }
}
