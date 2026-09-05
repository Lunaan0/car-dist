package com.ruoyi.backend.controller.app.store;

import com.ruoyi.backend.entity.dto.RegionPromotionApplicationSaveDTO;
import com.ruoyi.backend.entity.dto.RegionPromotionApplicationCancelDTO;
import com.ruoyi.backend.service.RegionPromotionService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店端区域公司资格进度与申请接口。 */
@Tag(name = "AppStoreRegionPromotion", description = "门店区域公司资格接口")
@RestController
@RequiredArgsConstructor
@RequestMapping("/app/store/region-promotion")
public class AppStoreRegionPromotionController {
    private final RegionPromotionService promotionService;

    @Operation(summary = "查询区域公司资格进度", description = "返回门店直推有效门店按行政区域分组后的资格进度和申请状态。")
    @GetMapping("/overview")
    public AjaxResult overview() {
        return AjaxResult.success(promotionService.overview(getRequiredDistUserId()));
    }

    @Operation(summary = "提交区域公司资格申请", description = "按当前门店直推的有效门店和目标行政区域预占申请名额。")
    @PostMapping("/applications")
    public AjaxResult submit(@Valid @RequestBody RegionPromotionApplicationSaveDTO dto) {
        return AjaxResult.success(promotionService.submit(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "撤销区域公司资格申请", description = "提交撤回理由，撤销尚未审核的申请并释放预占门店名额。")
    @PostMapping("/applications/{id}/cancel")
    public AjaxResult cancel(@PathVariable Long id, @Valid @RequestBody RegionPromotionApplicationCancelDTO dto) {
        promotionService.cancel(getRequiredDistUserId(), id, dto.getReason());
        return AjaxResult.success();
    }
}
