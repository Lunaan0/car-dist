package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.MarketingManagerAdminQueryDTO;
import com.ruoyi.backend.entity.dto.MarketingManagerAdminReviewDTO;
import com.ruoyi.backend.entity.vo.MarketingManagerAdminVO;
import com.ruoyi.backend.entity.vo.AppMarketingManagerStoreVO;
import com.ruoyi.backend.service.MarketingManagerOnboardingService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 营销主管申请查询与审核后台接口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-marketing-manager")
public class MarketingManagerController {

    private final MarketingManagerOnboardingService onboardingService;

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:list')")
    @GetMapping("/list")
    public Result<IPage<MarketingManagerAdminVO>> list(MarketingManagerAdminQueryDTO query) {
        return Result.success(onboardingService.listAdminApplications(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:list')")
    @GetMapping("/stores")
    public Result<List<AppMarketingManagerStoreVO>> stores() {
        return Result.success(onboardingService.listSelectableStores());
    }

    @Log(title = "营销主管申请审核通过", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:marketingManager:audit')")
    @PostMapping("/{userId}/approve")
    public Result<Void> approve(@PathVariable Long userId) {
        onboardingService.approveFromAdmin(SecurityUtils.getUserId(), userId);
        return Result.success();
    }

    @Log(title = "营销主管申请驳回", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:marketingManager:audit')")
    @PostMapping("/{userId}/reject")
    public Result<Void> reject(@PathVariable Long userId,
                               @Valid @RequestBody MarketingManagerAdminReviewDTO dto) {
        onboardingService.rejectFromAdmin(SecurityUtils.getUserId(), userId, dto.getReason());
        return Result.success();
    }
}
