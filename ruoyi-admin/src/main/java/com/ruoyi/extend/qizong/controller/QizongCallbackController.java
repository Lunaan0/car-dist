package com.ruoyi.extend.qizong.controller;

import com.ruoyi.server.provider.contract.*;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.extend.qizong.service.QizongCallbackReplayGuard;
import com.ruoyi.server.mq.BusinessEventTypes;
import com.ruoyi.server.mq.DistMqProperties;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.service.ContractProviderCallbackEventService;
import com.ruoyi.server.provider.contract.ElectronicSignProviderRegistry;
import com.ruoyi.server.service.IDistContractSignRecordService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 企宗回调接入层；合同状态机和 Outbox 仍由 server 通用业务服务负责。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/app/contract/provider/qizong")
@Slf4j
public class QizongCallbackController {
    private final IDistContractSignRecordService contractService;
    private final ElectronicSignProviderRegistry providerRegistry;
    private final QizongCallbackReplayGuard replayGuard;
    private final ContractProviderCallbackEventService callbackEventService;
    private final QizongProperties properties;
    private final IBusinessOutboxService outboxService;
    private final ObjectMapper objectMapper;
    private final DistMqProperties mqProperties;

    @PostMapping
    public ResponseEntity<AjaxResult> callback(@RequestBody String rawBody,
            @RequestHeader(value = "X-Qizong-Callback-Token", required = false) String token,
            HttpServletRequest request) {
        if (rawBody == null || rawBody.isBlank() || "{}".equals(rawBody.trim())) {
            return ResponseEntity.badRequest().body(AjaxResult.error("企宗电子签回调请求体不能为空"));
        }
        QizongCallbackReplayGuard.ReplayClaim replayClaim = null;
        ContractProviderCallbackEventService.Claim eventClaim = null;
        try {
            validateSource(request);
            if (properties.getCallbackToken() != null && !properties.getCallbackToken().isBlank()
                    && !constantTimeEquals(properties.getCallbackToken(), token)) {
                throw new ServiceException("企宗回调令牌无效");
            }
            var callback = providerRegistry.require("qizong").verifyAndDecodeCallback(rawBody, null);
            Long recordId;
            try {
                recordId = contractService.validateProviderCallback(callback);
            } catch (ServiceException exception) {
                if ("电子签流程尚未登记".equals(exception.getMessage())) {
                    // 外部流程创建成功但本地固化失败时，保留最小回调台账中的 flowId 供人工核对。
                    eventClaim = callbackEventService.register(callback, null);
                }
                throw exception;
            }
            eventClaim = callbackEventService.register(callback, recordId);
            if (eventClaim.duplicate()) return ResponseEntity.ok(AjaxResult.success());
            replayClaim = replayGuard.tryClaim(rawBody, callback.getMessageId());
            if (replayClaim == null) return ResponseEntity.ok(AjaxResult.success());
            if (asyncEnabled()) {
                java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
                java.util.Map<String, Object> callbackPayload = objectMapper.convertValue(callback,
                        new TypeReference<java.util.Map<String, Object>>() { });
                callbackPayload.remove("customerData");
                payload.put("callback", callbackPayload);
                payload.put("callbackEventId", eventClaim.event().getId());
                payload.put("contractRecordId", recordId);
                String idempotencyKey = BusinessEventTypes.QIZONG_CALLBACK_RECEIVED + ":"
                        + (callback.getMessageId() == null || callback.getMessageId().isBlank()
                        ? callback.getRawBodySha256() : callback.getMessageId());
                outboxService.append("contract", recordId, BusinessEventTypes.QIZONG_CALLBACK_RECEIVED,
                        idempotencyKey, payload);
            } else {
                contractService.applyProviderCallback(callback);
                callbackEventService.markProcessed(eventClaim.event().getId(), recordId, callback.getFlowStatus());
            }
            replayGuard.complete(replayClaim);
            return ResponseEntity.ok(AjaxResult.success());
        } catch (RuntimeException exception) {
            releaseQuietly(replayClaim);
            if (eventClaim != null && !eventClaim.duplicate()) {
                try { callbackEventService.markFailed(eventClaim.event().getId(), exception.getMessage()); }
                catch (RuntimeException eventException) {
                    log.error("写入企宗回调失败台账失败：{}", eventException.getMessage(), eventException);
                }
            }
            log.error("企宗电子签回调处理失败：{}", exception.getMessage(), exception);
            HttpStatus status = invalidCallback(exception) ? HttpStatus.BAD_REQUEST : HttpStatus.INTERNAL_SERVER_ERROR;
            return ResponseEntity.status(status).body(AjaxResult.error("企宗电子签回调处理失败，请稍后重试"));
        }
    }

    private void validateSource(HttpServletRequest request) {
        var allowed = properties.getCallbackAllowedHosts();
        if (allowed == null || allowed.stream().noneMatch(v -> v != null && !v.isBlank())) return;
        if (request == null) throw new ServiceException("企宗回调来源无法校验");
        String address = request.getRemoteAddr();
        String host = request.getRemoteHost();
        boolean matched = allowed.stream().filter(v -> v != null && !v.isBlank()).map(String::trim)
                .anyMatch(v -> v.equalsIgnoreCase(address) || v.equalsIgnoreCase(host));
        if (!matched) throw new ServiceException("企宗回调来源不在白名单内");
    }

    private boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) return false;
        return java.security.MessageDigest.isEqual(expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                actual.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private boolean asyncEnabled() {
        return mqProperties != null && mqProperties.isEnabled()
                && mqProperties.isPublisherEnabled() && mqProperties.isConsumerEnabled();
    }

    private boolean invalidCallback(RuntimeException exception) {
        String message = exception.getMessage();
        return message != null && (message.contains("缺少") || message.contains("不匹配")
                || message.contains("不支持") || message.contains("尚未登记") || message.contains("不一致")
                || message.contains("令牌无效") || message.contains("消息号并发冲突") || message.contains("正文")
                || message.contains("解析企宗回调") || message.contains("请求体") || message.contains("消息类型")
                || message.contains("来源不在白名单") || message.contains("来源无法校验"));
    }

    private void releaseQuietly(QizongCallbackReplayGuard.ReplayClaim claim) {
        if (claim == null) return;
        try { replayGuard.release(claim); }
        catch (RuntimeException exception) {
            log.error("释放企宗电子签回调处理锁失败：{}", exception.getMessage(), exception);
        }
    }
}
