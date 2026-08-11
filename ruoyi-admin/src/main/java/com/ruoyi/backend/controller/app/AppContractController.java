package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;
import com.ruoyi.backend.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.backend.service.ElectronicSignProvider;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.backend.service.TencentEssCallbackReplayGuard;
import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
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

@Tag(name = "AppContract", description = "App 合同接口")
@RestController
@RequestMapping("/app/contract")
@RequiredArgsConstructor
@Slf4j
public class AppContractController {

    private final IDistContractSignRecordService distContractSignRecordService;
    private final ElectronicSignProvider electronicSignProvider;
    private final TencentEssCallbackReplayGuard callbackReplayGuard;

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

    @Operation(summary = "确认合同已签署", description = "确认当前用户已完成签署，并同步更新对应业务摘要字段。")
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

    @Operation(summary = "推荐三位不同车主达标后生成营销主管劳务合同")
    @PostMapping("/marketing-manager/prepare")
    public AjaxResult prepareMarketingManagerContract() {
        return AjaxResult.success(distContractSignRecordService.prepareMarketingManagerContract(
            getRequiredDistUserId()));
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

    @Operation(summary = "发起正式腾讯电子签并获取 App H5 签署链接", description = "该入口不会执行本地模拟；正式签署配置或双方签署方案未就绪时直接拒绝。")
    @PostMapping("/{recordId}/sign-url")
    public AjaxResult startSigning(@PathVariable Long recordId) {
        ElectronicContractLaunchVO data = distContractSignRecordService.startSigning(
            getRequiredDistUserId(), recordId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "本地模拟完成代理经营协议签署", description = "仅允许在非生产环境模拟省、市或区县代理经营协议；不接受购车、门店、营销主管或区域授权合同。")
    @PostMapping("/{recordId}/simulate-sign")
    public AjaxResult simulateSigning(@PathVariable Long recordId) {
        ElectronicContractLaunchVO data = distContractSignRecordService.simulateSigning(
            getRequiredDistUserId(), recordId);
        return AjaxResult.success(data);
    }

    /**
     * 腾讯调用该端点时不携带 App 端令牌；在任意业务状态变更之前，由电子签提供方
     * 校验 Content-Signature 与原始请求体完全一致。
     */
    @PostMapping("/provider/tencent-ess/callback")
    public ResponseEntity<AjaxResult> tencentEssCallback(
            @RequestBody String rawBody,
            @RequestHeader(value = "Content-Signature", required = false) String contentSignature) {
        TencentEssCallbackReplayGuard.ReplayClaim claim = null;
        try {
            var callback = electronicSignProvider.verifyAndDecodeCallback(rawBody, contentSignature);
            claim = callbackReplayGuard.tryClaim(rawBody);
            if (claim == null) {
                return ResponseEntity.ok(AjaxResult.success());
            }
            distContractSignRecordService.applyProviderCallback(callback);
            callbackReplayGuard.complete(claim);
            return ResponseEntity.ok(AjaxResult.success());
        } catch (RuntimeException exception) {
            // 业务处理失败必须释放当前令牌，并返回真实非 2xx 状态，让腾讯按原报文继续重试。
            releaseCallbackClaimQuietly(claim);
            log.error("腾讯电子签回调处理失败：{}", exception.getMessage(), exception);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(AjaxResult.error("腾讯电子签回调处理失败，请稍后重试"));
        }
    }

    /** Redis 故障不能把本应返回给腾讯的 HTTP 500 再次转换成框架默认的 HTTP 200 异常响应。 */
    private void releaseCallbackClaimQuietly(TencentEssCallbackReplayGuard.ReplayClaim claim) {
        try {
            callbackReplayGuard.release(claim);
        } catch (RuntimeException releaseException) {
            log.error("释放腾讯电子签回调处理锁失败：{}", releaseException.getMessage(), releaseException);
        }
    }
}
