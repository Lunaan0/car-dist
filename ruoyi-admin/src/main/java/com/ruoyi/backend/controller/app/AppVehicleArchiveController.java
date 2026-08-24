package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.VehicleArchiveService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 车主本人可见的车辆电子档案；内部金融、审批及抵押资料由服务层统一裁剪。 */
@Tag(name = "AppVehicleArchive", description = "车主车辆电子档案")
@RestController
@RequestMapping("/app/order")
@RequiredArgsConstructor
public class AppVehicleArchiveController {

    private final VehicleArchiveService vehicleArchiveService;

    @Operation(summary = "查询本人订单车辆档案")
    @GetMapping("/{orderId}/vehicle-archive")
    public AjaxResult detail(@PathVariable Long orderId) {
        return AjaxResult.success(vehicleArchiveService.getAppDetail(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "预览本人车辆档案附件", description = "sourceKey 必须属于本人订单且属于客户可见分类。")
    @GetMapping("/{orderId}/vehicle-archive/files/preview")
    public AjaxResult preview(@PathVariable Long orderId, @RequestParam String sourceKey) {
        return AjaxResult.success(vehicleArchiveService.previewApp(
            getRequiredDistUserId(), orderId, sourceKey));
    }
}
