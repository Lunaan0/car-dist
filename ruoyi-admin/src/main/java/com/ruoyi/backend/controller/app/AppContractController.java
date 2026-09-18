package com.ruoyi.backend.controller.app;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;
import com.ruoyi.backend.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.backend.entity.dto.MarketingManagerStoreApplyDTO;
import com.ruoyi.backend.config.QizongProperties;
import com.ruoyi.backend.service.ContractProviderCallbackEventService;
import com.ruoyi.backend.service.ElectronicSignProviderRegistry;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.backend.service.MarketingManagerOnboardingService;
import com.ruoyi.backend.service.QizongCallbackReplayGuard;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.backend.mq.BusinessEventTypes;
import com.ruoyi.backend.mq.DistMqProperties;
import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@Tag(name = "AppContract", description = "App 合同接口")
@RestController
@RequestMapping("/app/contract")
@RequiredArgsConstructor
@Slf4j
public class AppContractController {

    private final IDistContractSignRecordService distContractSignRecordService;
    private final MarketingManagerOnboardingService marketingManagerOnboardingService;
    private final ElectronicSignProviderRegistry electronicSignProviderRegistry;
    private final QizongCallbackReplayGuard callbackReplayGuard;
    private final ContractProviderCallbackEventService callbackEventService;
    private final QizongProperties qizongProperties;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BusinessOutboxService businessOutboxService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ObjectMapper objectMapper;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private DistMqProperties distMqProperties;

    @Operation(summary = "查询签约中心", description = "返回当前用户的合同签约中心卡片列表。")
    @GetMapping("/sign-center")
    public AjaxResult getSignCenter() {
        Long distUserId = getRequiredDistUserId();
        AppContractSignCenterVO data = distContractSignRecordService.getSignCenter(distUserId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询合同详情", description = "返回当前用户可查看的合同详情信息。")
    @GetMapping("/{recordId}")
    public AjaxResult getContractDetail(@PathVariable Long recordId) {
        Long distUserId = getRequiredDistUserId();
        AppContractDetailVO data = distContractSignRecordService.getContractDetail(distUserId, recordId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "记录合同已查看", description = "记录当前用户首次查看合同的时间。")
    @PostMapping("/{recordId}/viewed")
    public AjaxResult markViewed(@PathVariable Long recordId) {
        Long distUserId = getRequiredDistUserId();
        AppContractDetailVO data = distContractSignRecordService.markViewed(distUserId, recordId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "已停用：App 手工确认合同", description = "保留旧客户端路由，但始终拒绝手工置为已签；模拟签约与企宗电子签分别走受保护的签署入口。")
    @PostMapping("/{recordId}/confirm-signed")
    public AjaxResult confirmSigned(@PathVariable Long recordId) {
        Long distUserId = getRequiredDistUserId();
        AppContractDetailVO data = distContractSignRecordService.confirmSigned(distUserId, recordId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "为已支付定金的本人购车订单生成综合合同")
    @PostMapping("/purchase/order/{orderId}/prepare")
    public AjaxResult preparePurchaseContract(@PathVariable Long orderId) {
        return AjaxResult.success(distContractSignRecordService.preparePurchaseContract(
            getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "获取营销主管劳务合作协议", description = "仅门店审核通过后的待签申请可获取合同；签署成功后主管资格才正式生效。")
    @PostMapping("/marketing-manager/prepare")
    public AjaxResult prepareMarketingManagerContract() {
        return AjaxResult.success(distContractSignRecordService.prepareMarketingManagerContract(
            getRequiredDistUserId()));
    }

    @Operation(summary = "查询营销主管可申请加入的门店分公司")
    @GetMapping("/marketing-manager/stores")
    public AjaxResult listMarketingManagerStores() {
        return AjaxResult.success(marketingManagerOnboardingService.listSelectableStores(
            getRequiredDistUserId()));
    }

    @Operation(summary = "查询营销主管门店申请、审核及签约状态")
    @GetMapping("/marketing-manager/application")
    public AjaxResult getMarketingManagerApplication() {
        return AjaxResult.success(marketingManagerOnboardingService.getApplication(
            getRequiredDistUserId()));
    }

    @Operation(summary = "选择门店分公司并提交营销主管加入申请")
    @PostMapping("/marketing-manager/application")
    public AjaxResult submitMarketingManagerApplication(
            @Valid @RequestBody MarketingManagerStoreApplyDTO dto) {
        return AjaxResult.success(marketingManagerOnboardingService.submitApplication(
            getRequiredDistUserId(), dto));
    }

    @Operation(summary = "生成门店合作电子合同")
    @PostMapping("/store/{storeId}/prepare")
    public AjaxResult prepareStoreCooperationContract(@PathVariable Long storeId) {
        return AjaxResult.success(distContractSignRecordService.prepareStoreCooperationContract(
            getRequiredDistUserId(), storeId));
    }

    @Operation(summary = "达到12家有效门店后生成省级区域授权合同")
    @PostMapping("/area-authorization/prepare")
    public AjaxResult prepareAreaAuthorizationContract() {
        return AjaxResult.success(distContractSignRecordService.prepareAreaAuthorizationContract(
            getRequiredDistUserId()));
    }

    @Operation(summary = "生成省、市或区县代理分公司经营协议", description = "为已绑定对应公司主体的省、市或区县代理账号生成经营协议。")
    @PostMapping("/region-operation/prepare")
    public AjaxResult prepareRegionOperationContract() {
        return AjaxResult.success(distContractSignRecordService.prepareRegionOperationContract(
            getRequiredDistUserId()));
    }

    @Operation(summary = "发起电子签并获取结果", description = "本地或测试环境开启模拟签约时直接完成业务闭环；关闭模拟后发起正式企宗电子签 App H5 流程。")
    @PostMapping("/{recordId}/sign-url")
    public AjaxResult startSigning(@PathVariable Long recordId) {
        ElectronicContractLaunchVO data = distContractSignRecordService.startSigning(
            getRequiredDistUserId(), recordId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询合同签署会话", description = "返回当前合同的渠道、版本、远端阶段和可执行动作；不会生成或持久化签署链接。")
    @GetMapping("/{recordId}/signing-session")
    public AjaxResult signingSession(@PathVariable Long recordId) {
        return AjaxResult.success(distContractSignRecordService.getSigningSession(getRequiredDistUserId(), recordId));
    }

    @Operation(summary = "本地模拟完成合同签署", description = "仅在受保护的非生产模拟环境开放，并复用正式签约后的同一业务生效链路。")
    @PostMapping("/{recordId}/simulate-sign")
    public AjaxResult simulateSigning(@PathVariable Long recordId) {
        ElectronicContractLaunchVO data = distContractSignRecordService.simulateSigning(
            getRequiredDistUserId(), recordId);
        return AjaxResult.success(data);
    }

    /** 企宗回调不携带 App 令牌；关联校验和幂等处理在进入业务状态机前完成。 */
    @PostMapping("/provider/qizong/callback")
    public ResponseEntity<AjaxResult> qizongCallback(
        @RequestBody String rawBody,
            @RequestHeader(value = "X-Qizong-Callback-Token", required = false) String callbackToken,
            HttpServletRequest request) {
        if (rawBody == null || rawBody.isBlank() || "{}".equals(rawBody.trim())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(AjaxResult.error("企宗电子签回调请求体不能为空"));
        }

        QizongCallbackReplayGuard.ReplayClaim claim = null;
        ContractProviderCallbackEventService.Claim eventClaim = null;

        try {
            validateCallbackSource(request);
            if (qizongProperties.getCallbackToken() != null && !qizongProperties.getCallbackToken().isBlank()
                && !constantTimeEquals(qizongProperties.getCallbackToken(), callbackToken)) {
                throw new ServiceException("企宗回调令牌无效");
            }
            // 回调来源由 URL 固定为企宗，不能因默认 Provider 切换而错误交给本地模拟实现。
            var callback = electronicSignProviderRegistry.require("qizong")
                .verifyAndDecodeCallback(rawBody, null);
            // 在进入 Outbox 前完成流程、主体和 customerData 关联校验，避免把无效回调当作已接收。
            Long callbackRecordId = distContractSignRecordService.validateProviderCallback(callback);
            eventClaim = callbackEventService.register(callback, callbackRecordId);
            if (eventClaim.duplicate()) {
                return ResponseEntity.ok(AjaxResult.success());
            }
            claim = callbackReplayGuard.tryClaim(rawBody, callback.getMessageId());
            if (claim == null) {
                return ResponseEntity.ok(AjaxResult.success());
            }
            if (isAsyncCallbackProcessingEnabled() && businessOutboxService != null && objectMapper != null) {
                java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
                // customerData 可能包含业务方自定义透传内容，HTTP 线程只用它计算关联摘要；
                // Outbox/RabbitMQ 不得持久化该原文，只传 SHA-256 摘要供异步状态机复核。
                java.util.Map<String, Object> callbackPayload = objectMapper.convertValue(callback,
                    new TypeReference<java.util.Map<String, Object>>() { });
                callbackPayload.remove("customerData");
                payload.put("callback", callbackPayload);
                payload.put("callbackEventId", eventClaim.event().getId());
                payload.put("contractRecordId", callbackRecordId);
                String idempotencyKey = BusinessEventTypes.QIZONG_CALLBACK_RECEIVED + ":"
                    + (callback.getMessageId() == null || callback.getMessageId().isBlank()
                        ? callback.getRawBodySha256() : callback.getMessageId());
                businessOutboxService.append("contract", callbackRecordId,
                    BusinessEventTypes.QIZONG_CALLBACK_RECEIVED, idempotencyKey, payload);
            } else {
                // 本地无 RabbitMQ 时保留同步兜底，避免开发环境写入无人消费的异步事件。
                distContractSignRecordService.applyProviderCallback(callback);
                callbackEventService.markProcessed(eventClaim.event().getId(), callbackRecordId,
                    callback.getFlowStatus());
            }
            callbackReplayGuard.complete(claim);
            return ResponseEntity.ok(AjaxResult.success());
        } catch (RuntimeException exception) {
            // 业务处理失败必须释放当前令牌；临时故障返回 5xx 让企宗重试，无效关联返回 4xx。
            releaseCallbackClaimQuietly(claim);
            if (eventClaim != null && !eventClaim.duplicate()) {
                try {
                    callbackEventService.markFailed(eventClaim.event().getId(), exception.getMessage());
                } catch (RuntimeException eventException) {
                    log.error("写入企宗回调失败台账失败：{}", eventException.getMessage(), eventException);
                }
            }
            log.error("企宗电子签回调处理失败：{}", exception.getMessage(), exception);
            HttpStatus status = isInvalidCallback(exception)
                ? HttpStatus.BAD_REQUEST : HttpStatus.INTERNAL_SERVER_ERROR;
            return ResponseEntity.status(status)
                .body(AjaxResult.error("企宗电子签回调处理失败，请稍后重试"));
        }
    }

    /**
     * 应用层只在显式配置时执行来源限制，且只信任 Servlet 容器解析出的对端地址。
     * 不读取可被客户端伪造的 X-Forwarded-* 请求头；生产环境应在网关先清洗并限制来源。
     */
    private void validateCallbackSource(HttpServletRequest request) {
        var allowed = qizongProperties.getCallbackAllowedHosts();
        if (allowed == null || allowed.stream().noneMatch(value -> value != null && !value.isBlank())) {
            return;
        }
        if (request == null) {
            throw new ServiceException("企宗回调来源无法校验");
        }
        String remoteAddress = request.getRemoteAddr();
        String remoteHost = request.getRemoteHost();
        boolean matched = allowed.stream()
            .filter(value -> value != null && !value.isBlank())
            .map(value -> value.trim())
            .anyMatch(value -> value.equalsIgnoreCase(remoteAddress) || value.equalsIgnoreCase(remoteHost));
        if (!matched) {
            throw new ServiceException("企宗回调来源不在白名单内");
        }
    }

    /** 保留测试和旧内部调用的兼容入口；配置来源白名单时必须传入真实请求对象。 */
    public ResponseEntity<AjaxResult> qizongCallback(String rawBody, String callbackToken) {
        return qizongCallback(rawBody, callbackToken, null);
    }

    private boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) return false;
        return java.security.MessageDigest.isEqual(
            expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
            actual.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private boolean isInvalidCallback(RuntimeException exception) {
        String message = exception.getMessage();
        return message != null && (message.contains("缺少") || message.contains("不匹配")
            || message.contains("不支持") || message.contains("尚未登记") || message.contains("不一致")
            || message.contains("令牌无效") || message.contains("消息号并发冲突")
             || message.contains("正文") || message.contains("解析企宗回调")
             || message.contains("请求体") || message.contains("消息类型")
             || message.contains("来源不在白名单") || message.contains("来源无法校验"));
    }

    private boolean isAsyncCallbackProcessingEnabled() {
        return distMqProperties != null && distMqProperties.isEnabled()
            && distMqProperties.isPublisherEnabled() && distMqProperties.isConsumerEnabled();
    }

    /** Redis 故障不能把本应返回给企宗的 HTTP 500 再次转换成框架默认的 HTTP 200 异常响应。 */
    private void releaseCallbackClaimQuietly(QizongCallbackReplayGuard.ReplayClaim claim) {
        try {
            callbackReplayGuard.release(claim);
        } catch (RuntimeException releaseException) {
            log.error("释放企宗电子签回调处理锁失败：{}", releaseException.getMessage(), releaseException);
        }
    }
}
