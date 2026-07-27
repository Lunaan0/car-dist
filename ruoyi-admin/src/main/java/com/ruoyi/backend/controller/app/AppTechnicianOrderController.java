package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.ServiceTechnicianDispatchService;
import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 技师对后台指派订单作出接单确认，不能绕过审核状态直接接单。 */
@Tag(name = "AppTechnicianOrder", description = "App 技师接单接口")
@RestController
@RequestMapping("/app/technician/orders")
@RequiredArgsConstructor
public class AppTechnicianOrderController {
    private final ServiceTechnicianDispatchService dispatchService;

    @Operation(summary = "确认接单", description = "仅审核通过且被明确指派的技师可确认对应维保或道路救援订单。")
    @PostMapping("/{orderType}/{orderId}/accept")
    public AjaxResult accept(@PathVariable String orderType, @PathVariable Long orderId) {
        dispatchService.accept(getRequiredDistUserId(), orderType, orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "开始服务", description = "已接单技师开始对应的维保或道路救援服务。")
    @PostMapping("/{orderType}/{orderId}/start")
    public AjaxResult start(@PathVariable String orderType, @PathVariable Long orderId) {
        dispatchService.start(getRequiredDistUserId(), orderType, orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "完成道路救援", description = "救援中的订单由被指派技师确认完工；维保完工需通过售后入口回写车辆里程。")
    @PostMapping("/{orderType}/{orderId}/complete")
    public AjaxResult complete(@PathVariable String orderType, @PathVariable Long orderId) {
        dispatchService.complete(getRequiredDistUserId(), orderType, orderId);
        return AjaxResult.success();
    }
}
