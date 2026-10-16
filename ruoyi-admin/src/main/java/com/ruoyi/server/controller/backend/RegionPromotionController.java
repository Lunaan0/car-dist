package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.RegionPromotionApprovalDTO;
import com.ruoyi.server.entity.dto.RegionPromotionConfigDTO;
import com.ruoyi.server.entity.dto.RegionPromotionApplicationCancelDTO;
import com.ruoyi.server.entity.vo.RegionPromotionApprovalResultVO;
import com.ruoyi.server.entity.vo.StoreAgentUpgradeApplicationVO;
import com.ruoyi.server.service.IDistRegionPromotionApplicationService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 区域公司资格规则和申请审核后台接口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-region-promotion")
public class RegionPromotionController {
    private final IDistRegionPromotionApplicationService promotionService;

    @PreAuthorize("@ss.hasPermi('dist:regionPromotion:config')")
    @GetMapping("/config")
    public Result<RegionPromotionConfigDTO> config() {
        return Result.success(promotionService.getConfig());
    }

    @Log(title = "区域公司资格门槛", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:regionPromotion:config')")
    @PutMapping("/config")
    public Result<Void> saveConfig(@Valid @RequestBody RegionPromotionConfigDTO dto) {
        promotionService.saveConfig(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:regionPromotion:list')")
    @GetMapping("/applications")
    public Result<IPage<StoreAgentUpgradeApplicationVO>> applications(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String targetLevel,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return Result.success(promotionService.listApplicationOverviews(status, targetLevel, pageNum, pageSize));
    }

    /** 返回申请详情和状态变更记录，供区域推广台账追溯业务处理过程。 */
    @PreAuthorize("@ss.hasPermi('dist:regionPromotion:list')")
    @GetMapping("/applications/{id}")
    public Result<java.util.Map<String, Object>> detail(@PathVariable Long id) {
        return Result.success(promotionService.storeAgentUpgradeDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:regionPromotion:audit')")
    @GetMapping("/applications/{id}/binding-options")
    public Result<java.util.Map<String, Object>> bindingOptions(@PathVariable Long id) {
        return Result.success(promotionService.bindingOptions(id));
    }

    @Log(title = "区域公司资格审批", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:regionPromotion:audit')")
    @PostMapping("/applications/{id}/approve")
    public Result<RegionPromotionApprovalResultVO> approve(@PathVariable Long id, @Valid @RequestBody RegionPromotionApprovalDTO dto) {
        RegionPromotionApprovalResultVO result = promotionService.approve(id, dto);
        return result == null
            ? Result.error("申请中的推荐门店已发生变化，申请已失效，请门店重新申请")
            : Result.success(result);
    }

    @Log(title = "区域公司资格驳回", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:regionPromotion:audit')")
    @PostMapping("/applications/{id}/reject")
    public Result<Void> reject(@PathVariable Long id, @RequestParam(required = false) String reason) {
        promotionService.reject(id, reason);
        return Result.success();
    }

    @Log(title = "区域公司资格申请撤回", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:regionPromotion:audit')")
    @PostMapping("/applications/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id, @Valid @RequestBody RegionPromotionApplicationCancelDTO dto) {
        promotionService.cancelByAdmin(id, dto.getReason());
        return Result.success();
    }
}
