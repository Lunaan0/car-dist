package com.ruoyi.server.controller.app;

import com.ruoyi.server.provider.money.MoneyNotificationVerifier;
import com.ruoyi.server.service.MoneyCallbackAuditService;
import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import com.ruoyi.server.provider.money.MoneyNotificationDigests;
import com.ruoyi.server.provider.money.MoneyNotificationException;
import com.ruoyi.server.provider.money.MoneyNotificationVerifier.Kind;
import com.ruoyi.server.provider.money.MoneyNotificationVerifier.Verified;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** 渠道回调不使用 App 令牌，必须通过渠道验签及本地身份核验。 */
@RestController
@Slf4j
@RequestMapping("/pay/notify")
@RequiredArgsConstructor
public class PaymentChannelNotifyController {
    private final MoneyNotificationVerifier verifier;
    private final MoneyCallbackAuditService audit;

    @PostMapping(value = "/alipay/{profileId}", produces = "text/plain;charset=UTF-8")
    public ResponseEntity<String> alipay(@PathVariable String profileId, HttpServletRequest request) {
        var input = request.getParameterMap();
        boolean accepted = accept(Provider.ALIPAY, Kind.PAYMENT, profileId, MoneyNotificationDigests.form(input), () -> {
            Map<String, String> parameters = new HashMap<>();
            input.forEach((key, values) -> {
                if (values == null || values.length != 1 || values[0] == null) throw invalid();
                parameters.put(key, values[0]);
            });
            return verifier.alipay(profileId, parameters);
        });
        return accepted ? ResponseEntity.ok("success") : ResponseEntity.status(500).body("failure");
    }

    @PostMapping("/wechat/{profileId}")
    public ResponseEntity<?> wechat(@PathVariable String profileId, @RequestBody String body, HttpServletRequest request) {
        return response(accept(Provider.WECHAT, Kind.PAYMENT, profileId, MoneyNotificationDigests.body(body),
            () -> verifier.wechatPaymentEvent(profileId, headers(request), body)));
    }

    @PostMapping("/wechat-refund/{profileId}")
    public ResponseEntity<?> wechatRefund(@PathVariable String profileId, @RequestBody String body, HttpServletRequest request) {
        return response(accept(Provider.WECHAT, Kind.REFUND, profileId, MoneyNotificationDigests.body(body),
            () -> verifier.wechatRefundEvent(profileId, headers(request), body)));
    }

    @PostMapping("/wechat-payout/{profileId}")
    public ResponseEntity<?> wechatPayout(@PathVariable String profileId, @RequestBody String body, HttpServletRequest request) {
        return response(accept(Provider.WECHAT, Kind.PAYOUT, profileId, MoneyNotificationDigests.body(body),
            () -> verifier.wechatPayoutEvent(profileId, headers(request), body)));
    }

    /** 验签并可靠入队后应答，请求线程不查单、不直接核销。 */
    private boolean accept(Provider provider, Kind kind, String profileId, MoneyNotificationDigests.Payload payload, Supplier<Verified> verification) {
        Long receiptId = null;
        try {
            receiptId = audit.receive(provider, kind, profileId, payload);
            if (payload.bytes() > 2 * 1024 * 1024 || profileId == null || !profileId.matches("[A-Za-z0-9_-]{1,64}")) throw invalid();
            audit.accept(receiptId, verification.get());
            return true;
        } catch (RuntimeException error) {
            String reason = error instanceof MoneyNotificationException rejected ? rejected.code().name() : "CONFIG_OR_STORAGE_ERROR";
            try { audit.reject(receiptId, reason); }
            catch (RuntimeException auditFailure) { log.warn("资金通知拒绝审计待检查: receiptId={}", receiptId); }
            // 不打印异常内容、报文、签名或收款账户。
            log.warn("资金通知未接受: receiptId={}, reason={}", receiptId, reason);
            return false;
        }
    }
    private ResponseEntity<?> response(boolean accepted) {
        return accepted ? ResponseEntity.noContent().build() : ResponseEntity.status(500).body(Map.of("code", "FAIL", "message", "失败"));
    }
    private MoneyNotificationException invalid() {
        return new MoneyNotificationException(MoneyNotificationException.Code.INPUT_INVALID);
    }

    private Map<String, String> headers(HttpServletRequest request) {
        Map<String, String> headers = new HashMap<>();
        for (String key : new String[]{"Wechatpay-Serial", "Wechatpay-Nonce", "Wechatpay-Timestamp", "Wechatpay-Signature"}) {
            var values = Collections.list(request.getHeaders(key));
            if (values.size() != 1 || values.get(0) == null || values.get(0).isBlank() || values.get(0).length() > 8192) throw invalid();
            headers.put(key, values.get(0));
        }
        return headers;
    }
}
