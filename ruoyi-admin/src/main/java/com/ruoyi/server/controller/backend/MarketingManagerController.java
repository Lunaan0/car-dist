package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.MarketingManagerAdminQueryDTO;
import com.ruoyi.server.entity.dto.MarketingManagerAdminReviewDTO;
import com.ruoyi.server.entity.dto.MarketingManagerApplicationQueryDTO;
import com.ruoyi.server.entity.vo.MarketingManagerAdminVO;
import com.ruoyi.server.entity.vo.AppMarketingManagerStoreVO;
import com.ruoyi.server.entity.vo.MarketingManagerApplicationDetailVO;
import com.ruoyi.server.entity.vo.MarketingManagerApplicationVO;
import com.ruoyi.server.entity.vo.MarketingManagerDetailVO;
import com.ruoyi.server.entity.vo.MarketingManagerRosterVO;
import com.ruoyi.server.entity.vo.MarketingManagerSummaryVO;
import com.ruoyi.server.entity.vo.MarketingManagerTeamMemberManageVO;
import com.ruoyi.server.entity.vo.MarketingManagerTeamOrderManageVO;
import com.ruoyi.server.service.MarketingManagerManagementService;
import com.ruoyi.server.service.MarketingManagerOnboardingService;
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
    private final MarketingManagerManagementService managementService;

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:list')")
    @GetMapping("/summary")
    public Result<MarketingManagerSummaryVO> summary() {
        return Result.success(managementService.getSummary());
    }

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:list')")
    @GetMapping("/list")
    public Result<IPage<MarketingManagerAdminVO>> list(MarketingManagerAdminQueryDTO query) {
        return Result.success(onboardingService.listAdminApplications(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:list')")
    @GetMapping("/applications")
    public Result<IPage<MarketingManagerApplicationVO>> applications(MarketingManagerApplicationQueryDTO query) {
        return Result.success(managementService.listApplications(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:query')")
    @GetMapping("/applications/{id}")
    public Result<MarketingManagerApplicationDetailVO> applicationDetail(@PathVariable Long id) {
        return Result.success(managementService.getApplicationDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:list')")
    @GetMapping("/managers")
    public Result<IPage<MarketingManagerRosterVO>> managers(Integer pageNum, Integer pageSize,
                                                              String keyword, Long storeId, Long companyId) {
        return Result.success(managementService.listManagers(pageNum, pageSize, keyword, storeId, companyId));
    }

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:query')")
    @GetMapping("/managers/{userId}")
    public Result<MarketingManagerDetailVO> managerDetail(@PathVariable Long userId) {
        return Result.success(managementService.getManagerDetail(userId));
    }

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:query')")
    @GetMapping("/managers/{userId}/members")
    public Result<IPage<MarketingManagerTeamMemberManageVO>> managerMembers(@PathVariable Long userId,
                                                                               Integer pageNum, Integer pageSize,
                                                                               String keyword, String roleType,
                                                                               String depthScope) {
        return Result.success(managementService.listManagerMembers(userId, pageNum, pageSize,
            keyword, roleType, depthScope));
    }

    @PreAuthorize("@ss.hasPermi('dist:marketingManager:query')")
    @GetMapping("/managers/{userId}/orders")
    public Result<IPage<MarketingManagerTeamOrderManageVO>> managerOrders(@PathVariable Long userId,
                                                                            Integer pageNum, Integer pageSize) {
        return Result.success(managementService.listManagerOrders(userId, pageNum, pageSize));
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
