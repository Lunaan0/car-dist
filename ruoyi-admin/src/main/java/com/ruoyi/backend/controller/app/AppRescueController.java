package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.RescueOrderCreateDTO;
import com.ruoyi.backend.entity.vo.AppRescueVO;
import com.ruoyi.backend.service.AppRescueService;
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
 * App 道路救援接口。
 * controller 只负责接收请求并调用 service，不在这里处理实体转 VO、默认值或业务分支。
 */
@Tag(name = "AppRescue", description = "App 道路救援接口")
@RestController
@RequestMapping("/app/rescue")
@RequiredArgsConstructor
public class AppRescueController extends AppControllerSupport {

    private final AppRescueService appRescueService;

    @Operation(summary = "查询道路救援服务项", description = "返回 App 端可发起的道路救援服务列表，只包含启用中的服务。")
    @GetMapping("/services")
    public AjaxResult listServices() {
        List<AppRescueVO.ServiceItemVO> data = appRescueService.listServices();
        return AjaxResult.success(data);
    }

    @Operation(summary = "提交道路救援", description = "当前 App 用户提交道路救援申请。")
    @PostMapping("/orders")
    public AjaxResult createOrder(@Valid @RequestBody RescueOrderCreateDTO request) {
        Long distUserId = getRequiredDistUserId();
        return AjaxResult.success(appRescueService.createOrder(distUserId, request));
    }

    @Operation(summary = "查询我的救援订单", description = "返回当前 App 用户自己的道路救援订单列表。")
    @GetMapping("/orders")
    public AjaxResult listOrders() {
        Long distUserId = getRequiredDistUserId();
        return AjaxResult.success(appRescueService.listOrders(distUserId));
    }

    @Operation(summary = "查询救援订单详情", description = "返回当前 App 用户自己的救援订单详情。")
    @GetMapping("/orders/{orderId}")
    public AjaxResult getOrderDetail(@PathVariable Long orderId) {
        Long distUserId = getRequiredDistUserId();
        return AjaxResult.success(appRescueService.getOrderDetail(distUserId, orderId));
    }
}
