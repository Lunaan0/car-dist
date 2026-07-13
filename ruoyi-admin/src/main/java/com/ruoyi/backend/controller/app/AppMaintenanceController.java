package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.entity.vo.AppMaintenanceVO;
import com.ruoyi.backend.service.AppMaintenanceService;
import com.ruoyi.backend.utils.AppControllerSupport;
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

import java.util.List;

/**
 * App 上门维保接口。
 * controller 仅负责协议层协调，不承担当前用户校验、默认值兜底或 VO 组装逻辑。
 */
@Tag(name = "AppMaintenance", description = "App 上门维保接口")
@RestController
@RequestMapping("/app/maintenance")
@RequiredArgsConstructor
public class AppMaintenanceController extends AppControllerSupport {

    private final AppMaintenanceService appMaintenanceService;

    @Operation(summary = "查询上门维保服务项", description = "返回 App 端可预约的上门维保服务项列表，只包含启用中的服务。")
    @GetMapping("/services")
    public AjaxResult listServices() {
        List<AppMaintenanceVO.ServiceItemVO> data = appMaintenanceService.listServices();
        return AjaxResult.success(data);
    }

    @Operation(summary = "提交上门维保预约", description = "当前 App 用户提交上门维保预约。")
    @PostMapping("/order")
    public AjaxResult createOrder(@Valid @RequestBody MaintenanceOrderDTO dto) {
        Long distUserId = getRequiredDistUserId();
        return AjaxResult.success(appMaintenanceService.createOrder(distUserId, dto));
    }

    @Operation(summary = "查询我的维保订单", description = "返回当前 App 用户自己的上门维保订单列表。")
    @GetMapping("/orders")
    public AjaxResult listOrders() {
        Long distUserId = getRequiredDistUserId();
        return AjaxResult.success(appMaintenanceService.listOrders(distUserId));
    }

    @Operation(summary = "查询维保订单详情", description = "返回当前 App 用户自己的维保订单详情。")
    @GetMapping("/orders/{orderId}")
    public AjaxResult getOrderDetail(@PathVariable Long orderId) {
        Long distUserId = getRequiredDistUserId();
        return AjaxResult.success(appMaintenanceService.getOrderDetail(distUserId, orderId));
    }
}
