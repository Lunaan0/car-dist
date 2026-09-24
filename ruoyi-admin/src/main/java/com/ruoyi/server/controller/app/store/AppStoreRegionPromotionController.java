package com.ruoyi.server.controller.app.store;

import com.ruoyi.server.entity.dto.RegionPromotionApplicationSaveDTO;
import com.ruoyi.server.entity.dto.RegionPromotionApplicationCancelDTO;
import com.ruoyi.server.entity.dto.RegionPromotionPasswordSetupDTO;
import com.ruoyi.server.service.IDistContractSignRecordService;
import com.ruoyi.server.service.IDistRegionPromotionApplicationService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店端区域公司资格进度与申请接口。 */
@Tag(name = "AppStoreRegionPromotion", description = "门店区域公司资格接口")
@RestController
@RequiredArgsConstructor
@RequestMapping("/app/store/region-promotion")
public class AppStoreRegionPromotionController {
    private final IDistRegionPromotionApplicationService promotionService;
    private final IDistContractSignRecordService contractSignRecordService;

    @Operation(summary = "查询区域公司资格进度", description = "返回门店直推有效门店按行政区域分组后的资格进度和申请状态。")
    @GetMapping(value = "/overview", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
    public AjaxResult overview() {
        return AjaxResult.success(promotionService.overview(getRequiredDistUserId()));
    }

    @Operation(summary = "提交区域公司资格申请", description = "按当前门店直推的有效门店和目标行政区域预占申请名额。")
    @PostMapping(value = "/applications", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
    public AjaxResult submit(@Valid @RequestBody RegionPromotionApplicationSaveDTO dto) {
        return AjaxResult.success(promotionService.submit(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "撤销区域公司资格申请", description = "提交撤回理由，撤销尚未审核的申请并释放预占门店名额。")
    @PostMapping(value = "/applications/{id}/cancel", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
    public AjaxResult cancel(@PathVariable Long id, @Valid @RequestBody RegionPromotionApplicationCancelDTO dto) {
        promotionService.cancel(getRequiredDistUserId(), id, dto.getReason());
        return AjaxResult.success();
    }

    @Operation(summary = "生成区域经营协议", description = "仅原申请门店可为已审核通过的区域资格申请生成或继续签署经营协议。")
    @PostMapping(value = "/applications/{id}/contract/prepare", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
    public AjaxResult prepareContract(@PathVariable Long id) {
        return AjaxResult.success(contractSignRecordService.prepareRegionPromotionContract(getRequiredDistUserId(), id));
    }

    @Operation(summary = "获取区域经营协议签署地址", description = "仅原申请门店可进入企宗电子签或测试签署流程。")
    @PostMapping(value = "/applications/{id}/contract/sign-url", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
    public AjaxResult startContractSigning(@PathVariable Long id) {
        return AjaxResult.success(contractSignRecordService.startRegionPromotionSigning(getRequiredDistUserId(), id));
    }

    @Operation(summary = "查询区域经营协议签署状态", description = "原申请门店从电子签页面返回后刷新当前申请的签署会话。")
    @GetMapping(value = "/applications/{id}/contract/signing-session", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
    public AjaxResult getContractSigningSession(@PathVariable Long id) {
        return AjaxResult.success(contractSignRecordService.getRegionPromotionSigningSession(getRequiredDistUserId(), id));
    }

    @Operation(summary = "设置代理账号密码", description = "经营协议签署成功后，仅原申请门店可设置首次代理账号密码并正式启用账号。")
    @PostMapping(value = "/applications/{id}/agent-password", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
    public AjaxResult setupAgentPassword(@PathVariable Long id, @Valid @RequestBody RegionPromotionPasswordSetupDTO dto) {
        promotionService.setupPasswordByStore(getRequiredDistUserId(), id, dto);
        return AjaxResult.success();
    }
}
