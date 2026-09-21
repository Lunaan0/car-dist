package com.ruoyi.server.controller.app.store;

import com.ruoyi.server.entity.dto.RegionPromotionApplicationSaveDTO;
import com.ruoyi.server.service.IDistRegionPromotionApplicationService;
import com.ruoyi.common.core.domain.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店达标升级代理申请接口。业务员不会进入此控制器。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/app/store/agent-upgrade")
public class AppStoreAgentUpgradeController {
    private final IDistRegionPromotionApplicationService service;
    /** 兼容历史 App 地址，实际数据统一写入区域公司资格申请表。 */
    @GetMapping("/overview") public AjaxResult overview() { return AjaxResult.success(service.overview(getRequiredDistUserId())); }
    @PostMapping("/applications") public AjaxResult submit(@Valid @RequestBody RegionPromotionApplicationSaveDTO dto) { return AjaxResult.success(service.submit(getRequiredDistUserId(), dto)); }
    @PostMapping("/applications/{id}/cancel") public AjaxResult cancel(@PathVariable Long id) { service.cancel(getRequiredDistUserId(), id); return AjaxResult.success(); }
}
