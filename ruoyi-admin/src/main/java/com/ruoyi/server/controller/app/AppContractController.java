package com.ruoyi.server.controller.app;

import com.ruoyi.server.entity.vo.AppContractDetailVO;
import com.ruoyi.server.entity.vo.AppContractSignCenterVO;
import com.ruoyi.server.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.server.entity.dto.MarketingManagerStoreApplyDTO;
import com.ruoyi.server.service.IDistContractSignRecordService;
import com.ruoyi.server.service.MarketingManagerOnboardingService;
import com.ruoyi.server.exceptions.ElectronicSignFlowCreationException;
import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;

@Tag(name = "AppContract", description = "App 合同接口")
@RestController
@RequestMapping("/app/contract")
@RequiredArgsConstructor
public class AppContractController {

    private final IDistContractSignRecordService distContractSignRecordService;
    private final MarketingManagerOnboardingService marketingManagerOnboardingService;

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

    @Operation(summary = "为符合条件的本人购车订单生成购车合同")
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

    @Deprecated
    @Operation(summary = "已停用：历史省级区域授权合同", description = "新签约统一使用省级事业合伙人服务协议。")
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

    @Operation(summary = "发起电子签小程序签署", description = "正式环境返回企宗微信小程序路径；不提供 H5 签署链接。")
    @PostMapping("/{recordId}/signing-launch")
    public AjaxResult startSigningLaunch(@PathVariable Long recordId) {
        try {
            ElectronicContractLaunchVO data = distContractSignRecordService.startSigning(
                getRequiredDistUserId(), recordId);
            return AjaxResult.success(data);
        } catch (ElectronicSignFlowCreationException exception) {
            // 企宗已返回明确业务原因时透传安全的错误摘要，避免 App 只显示“系统异常”。
            return AjaxResult.error(exception.getMessage());
        }
    }

    @Operation(summary = "生成购车客户分销商授权及转介绍奖励合同", description = "仅关联购车合同签署完成后可发起；该合同签署完成才开放推广和转介绍收益。")
    @PostMapping("/distributor-authorization/order/{orderId}/prepare")
    public AjaxResult prepareDistributorAuthorizationContract(@PathVariable Long orderId) {
        return AjaxResult.success(distContractSignRecordService.prepareDistributorAuthorizationContract(
            getRequiredDistUserId(), orderId));
    }

    /** 兼容已发布 App；返回与 signing-launch 完全相同的小程序结构，不再返回 H5 地址。 */
    @Deprecated
    @PostMapping("/{recordId}/sign-url")
    public AjaxResult startSigningLegacy(@PathVariable Long recordId) {
        return startSigningLaunch(recordId);
    }

    @Operation(summary = "查询合同签署会话", description = "返回当前合同的渠道、版本、远端阶段和可执行动作；不会生成或持久化签署链接。")
    @GetMapping("/{recordId}/signing-session")
    public AjaxResult signingSession(@PathVariable Long recordId) {
        return AjaxResult.success(distContractSignRecordService.getSigningSession(getRequiredDistUserId(), recordId));
    }

    @Operation(summary = "获取本人合同只读预览链接", description = "购车订单本人或营销主管劳务合同参与人可按需获取企宗只读预览地址。")
    @GetMapping("/{recordId}/preview-url")
    public AjaxResult previewUrl(@PathVariable Long recordId) {
        return AjaxResult.success(java.util.Map.of("url",
            distContractSignRecordService.createReadOnlyPreviewUrl(getRequiredDistUserId(), recordId)));
    }

    @Operation(summary = "本地模拟完成合同签署", description = "仅在受保护的非生产模拟环境开放，并复用正式签约后的同一业务生效链路。")
    @PostMapping("/{recordId}/simulate-sign")
    public AjaxResult simulateSigning(@PathVariable Long recordId) {
        ElectronicContractLaunchVO data = distContractSignRecordService.simulateSigning(
            getRequiredDistUserId(), recordId);
        return AjaxResult.success(data);
    }

}
