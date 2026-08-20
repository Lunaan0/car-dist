package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.entity.dto.MaintenanceAppointmentChangeCreateDTO;
import com.ruoyi.backend.entity.dto.MaintenanceAppointmentChangeDecisionDTO;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewCreateDTO;
import com.ruoyi.backend.entity.dto.ServiceOrderCancelDTO;
import com.ruoyi.backend.entity.vo.AppMaintenanceVO;
import com.ruoyi.backend.service.AppMaintenanceService;
import com.ruoyi.backend.service.MaintenanceAppointmentChangeService;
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
public class AppMaintenanceController {

    private final AppMaintenanceService appMaintenanceService;
    private final IServiceOrderReviewService serviceOrderReviewService;
    private final MaintenanceAppointmentChangeService appointmentChangeService;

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

    @Operation(summary = "查询维保预约资格", description = "存在已完成但未支付的维保订单时不可继续预约，并返回待支付订单数量。")
    @GetMapping("/appointment-eligibility")
    public AjaxResult getAppointmentEligibility() {
        return AjaxResult.success(appMaintenanceService.getAppointmentEligibility(getRequiredDistUserId()));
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

    @Operation(summary = "发起维保预约改期", description = "待接单订单由车主直接改期；已接单订单创建申请并等待技师确认。")
    @PostMapping("/orders/{orderId}/appointment-changes")
    public AjaxResult createAppointmentChange(@PathVariable Long orderId,
                                               @Valid @RequestBody MaintenanceAppointmentChangeCreateDTO dto) {
        return AjaxResult.success(appointmentChangeService.createByOwner(getRequiredDistUserId(), orderId, dto));
    }

    @Operation(summary = "查询维保预约改期历史", description = "返回当前车主订单的全部改期原始记录。")
    @GetMapping("/orders/{orderId}/appointment-changes")
    public AjaxResult listAppointmentChanges(@PathVariable Long orderId) {
        return AjaxResult.success(appointmentChangeService.listByOwner(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "处理技师改期申请", description = "车主对技师发起的待确认改期申请执行同意或拒绝。")
    @PostMapping("/orders/{orderId}/appointment-changes/{changeId}/decision")
    public AjaxResult decideAppointmentChange(@PathVariable Long orderId, @PathVariable Long changeId,
                                               @Valid @RequestBody MaintenanceAppointmentChangeDecisionDTO dto) {
        return AjaxResult.success(appointmentChangeService.decideByOwner(
            getRequiredDistUserId(), orderId, changeId, dto));
    }

    @Operation(summary = "撤回车主改期申请", description = "仅改期发起人可在申请待确认且未到期时撤回。")
    @PostMapping("/orders/{orderId}/appointment-changes/{changeId}/withdraw")
    public AjaxResult withdrawAppointmentChange(@PathVariable Long orderId, @PathVariable Long changeId) {
        return AjaxResult.success(appointmentChangeService.withdrawByOwner(
            getRequiredDistUserId(), orderId, changeId));
    }

    @Operation(summary = "查询接单维保技师信息", description = "仅订单已接单后返回接单技师的电话、从业年限、评分和服务量。")
    @GetMapping("/orders/{orderId}/technician")
    public AjaxResult getOrderTechnician(@PathVariable Long orderId) {
        return AjaxResult.success(appMaintenanceService.getOrderTechnician(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "取消维保订单", description = "当前用户仅可取消自己尚未接单的维保预约，并记录取消原因。")
    @PostMapping("/orders/{orderId}/cancel")
    public AjaxResult cancelOrder(@PathVariable Long orderId, @Valid @RequestBody ServiceOrderCancelDTO dto) {
        appMaintenanceService.cancelOrder(getRequiredDistUserId(), orderId, dto.getReason());
        return AjaxResult.success();
    }

    @Operation(summary = "提交维保订单评价", description = "仅订单本人可对已完成维保订单提交一次评价。")
    @PostMapping("/orders/{orderId}/review")
    public AjaxResult createReview(@PathVariable Long orderId, @Valid @RequestBody ServiceOrderReviewCreateDTO dto) {
        return AjaxResult.success(serviceOrderReviewService.create(
            IServiceOrderReviewService.ORDER_TYPE_MAINTENANCE, getRequiredDistUserId(), orderId, dto));
    }

    @Operation(summary = "查询维保订单评价", description = "返回当前用户订单的原始评价数据，未评价时返回空数据。")
    @GetMapping("/orders/{orderId}/review")
    public AjaxResult getReview(@PathVariable Long orderId) {
        return AjaxResult.success(serviceOrderReviewService.get(
            IServiceOrderReviewService.ORDER_TYPE_MAINTENANCE, getRequiredDistUserId(), orderId));
    }
}
