package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.RegionPromotionApprovalDTO;
import com.ruoyi.server.entity.dto.RegionPromotionApplicationCancelDTO;
import com.ruoyi.server.entity.dto.StoreAgentUpgradeApplicationQueryDTO;
import com.ruoyi.server.entity.dto.StoreAgentUpgradeAgentAccountDTO;
import com.ruoyi.server.entity.vo.StoreAgentUpgradeApplicationVO;
import com.ruoyi.server.entity.vo.RegionPromotionApprovalResultVO;
import com.ruoyi.server.entity.vo.StoreAgentUpgradeAgentAccountVO;
import com.ruoyi.server.service.IDistRegionPromotionApplicationService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** 门店代理升级申请后台审核接口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-store-agent-upgrade")
public class StoreAgentUpgradeController {
    private final IDistRegionPromotionApplicationService service;
    @GetMapping("/applications")
    @PreAuthorize("@ss.hasPermi('dist:storeAgentUpgrade:list')")
    public Result<IPage<StoreAgentUpgradeApplicationVO>> list(StoreAgentUpgradeApplicationQueryDTO query) {
        return Result.success(service.listStoreAgentUpgradeApplications(query));
    }
    @GetMapping("/applications/{id}")
    @PreAuthorize("@ss.hasPermi('dist:storeAgentUpgrade:detail')")
    public Result<?> detail(@PathVariable Long id) {
        return Result.success(service.storeAgentUpgradeDetail(id));
    }
    @GetMapping("/applications/{id}/binding-options")
    @PreAuthorize("@ss.hasPermi('dist:storeAgentUpgrade:list')")
    public Result<?> bindingOptions(@PathVariable Long id) {
        return Result.success(service.bindingOptions(id));
    }
    @Log(title = "门店升级代理账号新增", businessType = BusinessType.INSERT)
    @PostMapping("/applications/{id}/agent-account")
    @PreAuthorize("@ss.hasPermi('dist:storeAgentUpgrade:approve') and @ss.hasPermi('dist:user:add')")
    public Result<StoreAgentUpgradeAgentAccountVO> createAgentAccount(@PathVariable Long id,
                                                                       @Valid @RequestBody StoreAgentUpgradeAgentAccountDTO dto) {
        return Result.success(service.createAgentAccount(id, dto));
    }
    @Log(title = "门店升级代理审核", businessType = BusinessType.UPDATE)
    @PostMapping("/applications/{id}/approve")
    @PreAuthorize("@ss.hasPermi('dist:storeAgentUpgrade:approve')")
    public Result<RegionPromotionApprovalResultVO> approve(@PathVariable Long id, @Valid @RequestBody RegionPromotionApprovalDTO dto) {
        RegionPromotionApprovalResultVO result = service.approve(id, dto);
        return result == null
            ? Result.error("申请中的推荐门店已发生变化，申请已失效，请门店重新申请")
            : Result.success(result);
    }
    @Log(title = "门店升级代理驳回", businessType = BusinessType.UPDATE)
    @PostMapping("/applications/{id}/reject")
    @PreAuthorize("@ss.hasPermi('dist:storeAgentUpgrade:reject')")
    public Result<Void> reject(@PathVariable Long id, @RequestParam(required = false) String reason) {
        service.reject(id, reason);
        return Result.success();
    }

    @Log(title = "门店升级代理申请撤回", businessType = BusinessType.UPDATE)
    @PostMapping("/applications/{id}/cancel")
    @PreAuthorize("@ss.hasPermi('dist:storeAgentUpgrade:reject')")
    public Result<Void> cancel(@PathVariable Long id, @Valid @RequestBody RegionPromotionApplicationCancelDTO dto) {
        service.cancelByAdmin(id, dto.getReason());
        return Result.success();
    }
}
