package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.AppOrganizationDashboardVO;
import com.ruoyi.backend.service.AppOrganizationDashboardService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

@Tag(name = "AppOrganizationDashboard", description = "App 门店和代理组织仪表盘接口")
@RestController
@RequestMapping("/app/workbench")
@RequiredArgsConstructor
public class AppWorkbenchController {

    private final AppOrganizationDashboardService appOrganizationDashboardService;

    @Operation(summary = "查询门店或代理组织仪表盘", description = "按当前 App 用户的门店或区域代理组织范围，返回本月订单、销售额、本人收益和直属组织数据。")
    @GetMapping("/organization-home")
    public AjaxResult getOrganizationHome() {
        AppOrganizationDashboardVO dashboard = appOrganizationDashboardService.getDashboard(getRequiredDistUserId());
        if (dashboard == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(dashboard);
    }
}
