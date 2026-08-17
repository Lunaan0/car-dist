package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.VehicleMaintenancePlanService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 车主 App 查询名下已交付车辆的保养计划。 */
@Tag(name = "AppVehicleMaintenance", description = "车主车辆保养计划")
@RestController
@RequestMapping("/app/user")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppVehicleMaintenanceController {
    private final VehicleMaintenancePlanService service;

    @Operation(summary = "查询名下车辆保养计划", description = "返回当前用户全部已交付车辆的人工登记里程、目标里程、计划状态和提醒设置原始数据。")
    @GetMapping("/vehicle-maintenance-plans")
    public AjaxResult listPlans() {
        return AjaxResult.success(service.listOwnerPlans(getRequiredDistUserId()));
    }
}
