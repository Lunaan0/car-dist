package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.RescueOrderCreateDTO;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewCreateDTO;
import com.ruoyi.backend.entity.dto.ServiceOrderCancelDTO;
import com.ruoyi.backend.entity.vo.AppRescueVO;
import com.ruoyi.backend.service.AppRescueService;
import com.ruoyi.backend.service.IServiceOrderReviewService;
import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * App 道路救援接口。
 * controller 只负责接收请求并调用 service，不在这里处理实体转 VO、默认值或业务分支。
 */
@Tag(name = "AppRescue", description = "App 道路救援接口")
@RestController
@RequestMapping("/app/rescue")
@RequiredArgsConstructor
public class AppRescueController {

    private final AppRescueService appRescueService;
    private final IServiceOrderReviewService serviceOrderReviewService;

    @Operation(summary = "查询道路救援急救热线", description = "返回道路救援页一键呼叫使用的原始数字号码。")
    @GetMapping("/emergency-contact")
    public AjaxResult getEmergencyContact() {
        return AjaxResult.success(appRescueService.getEmergencyContact());
    }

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

    @Operation(summary = "查询救援技师当前服务表现", description = "仅返回当前用户救援订单已接单技师的实时累计服务量和服务评分，不参与地图轮询。")
    @GetMapping("/orders/{orderId}/technician-performance")
    public AjaxResult getTechnicianPerformance(@PathVariable Long orderId) {
        return AjaxResult.success(appRescueService.getTechnicianPerformance(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "查询救援实时位置", description = "技师接单后返回双方最新位置、行车距离和预计到达时间；待接单或位置未上报时不返回预计到达时间。")
    @GetMapping("/orders/{orderId}/tracking")
    public AjaxResult getOrderTracking(@PathVariable Long orderId,
                                       @RequestParam(required = false) BigDecimal longitude,
                                       @RequestParam(required = false) BigDecimal latitude) {
        return AjaxResult.success(appRescueService.getOrderTracking(
            getRequiredDistUserId(), orderId, longitude, latitude));
    }

    @Operation(summary = "取消救援订单", description = "当前用户仅可取消自己状态为 0、技师尚未确认接单的救援订单，并记录取消原因。")
    @PostMapping("/orders/{orderId}/cancel")
    public AjaxResult cancelOrder(@PathVariable Long orderId, @Valid @RequestBody ServiceOrderCancelDTO dto) {
        appRescueService.cancelOrder(getRequiredDistUserId(), orderId, dto.getReason());
        return AjaxResult.success();
    }

    @Operation(summary = "提交救援订单评价", description = "仅订单本人可对已完成救援订单提交一次评价。")
    @PostMapping("/orders/{orderId}/review")
    public AjaxResult createReview(@PathVariable Long orderId, @Valid @RequestBody ServiceOrderReviewCreateDTO dto) {
        return AjaxResult.success(serviceOrderReviewService.create(
            IServiceOrderReviewService.ORDER_TYPE_RESCUE, getRequiredDistUserId(), orderId, dto));
    }

    @Operation(summary = "查询救援订单评价", description = "返回当前用户订单的原始评价数据，未评价时返回空数据。")
    @GetMapping("/orders/{orderId}/review")
    public AjaxResult getReview(@PathVariable Long orderId) {
        return AjaxResult.success(serviceOrderReviewService.get(
            IServiceOrderReviewService.ORDER_TYPE_RESCUE, getRequiredDistUserId(), orderId));
    }
}
