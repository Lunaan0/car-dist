package com.ruoyi.server.controller.app;

import com.ruoyi.server.entity.dto.CreateOrderDTO;
import com.ruoyi.server.entity.dto.CarOrderCancelDTO;
import com.ruoyi.server.entity.dto.OrderFeeConfirmDTO;
import com.ruoyi.server.entity.dto.OrderContractFeeConfirmDTO;
import com.ruoyi.server.entity.dto.OrderDeliveryRejectDTO;
import com.ruoyi.server.entity.vo.OrderDeliveryVO;
import com.ruoyi.server.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.server.entity.vo.AppRepaymentOverviewVO;
import com.ruoyi.server.entity.vo.OrderDetailVo;
import com.ruoyi.server.service.ICarOrderService;
import com.ruoyi.server.service.IOrderService;
import com.ruoyi.server.service.IDistDepartmentTaskService;
import com.ruoyi.server.service.PurchaseFeeFinalizationService;
import com.ruoyi.server.service.OrderDeliveryService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "AppOrder", description = "App 购车订单接口")
@RestController
@RequestMapping("/app/order")
@RequiredArgsConstructor
public class AppOrderController {

    private final ICarOrderService carOrderService;
    private final IOrderService orderService;
    private final IDistDepartmentTaskService orderDepartmentTaskService;
    private final PurchaseFeeFinalizationService purchaseFeeFinalizationService;
    private final OrderDeliveryService orderDeliveryService;
    @org.springframework.beans.factory.annotation.Autowired
    private com.ruoyi.server.service.MoneyCarCancellationService carCancellations;
    @Operation(summary = "车主本人创建购车订单", description = "买方固定为当前登录车主；保存车型、颜色、门店、全款/按揭和收益归属快照，暂不锁定具体实车。")
    @PostMapping("/create")
    public AjaxResult create(@Validated @RequestBody CreateOrderDTO dto) {
        Long distUserId = getRequiredDistUserId();
        // 创建结果沿用 App 订单详情模型，避免将经办人、部门和结算等后台字段暴露给客户端。
        OrderDetailVo order = orderService.createOrder(distUserId, dto);
        return AjaxResult.success(order);
    }

    @Operation(summary = "查询我的购车订单", description = "分页返回当前登录用户作为下单人或购车客户的订单，不暴露其他用户订单。")
    @GetMapping("/list")
    public AjaxResult list(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Long distUserId = getRequiredDistUserId();
        IPage<OrderDetailVo> page = orderService.listAppOrders(distUserId, pageNum, pageSize);
        return AjaxResult.success(page);
    }

    @Operation(summary = "查询购车订单详情", description = "返回当前 App 用户自己的订单与价格快照；免费车订单同时返回兑换、核销、交付和牌证进度摘要，不返回 VIN 或交付凭证。")
    @GetMapping("/{orderId}")
    public AjaxResult detail(@PathVariable Long orderId) {
        Long distUserId = getRequiredDistUserId();
        OrderDetailVo detail = orderService.getAppDetail(distUserId, orderId);
        return AjaxResult.success(detail);
    }

    @Operation(summary = "取消购车订单", description = "客户仅可取消自己的未交付购车订单；取消成功后会释放锁定实车，并冲正该订单已预发的业务员提成。")
    @PostMapping("/{orderId}/cancel")
    public AjaxResult cancel(@PathVariable Long orderId, @Valid @RequestBody CarOrderCancelDTO dto) {
        orderService.cancelAppOrder(getRequiredDistUserId(), orderId, dto.getReason());
        return AjaxResult.success(carCancellations.get(getRequiredDistUserId(),orderId));
    }

    @GetMapping("/{orderId}/cancellation")
    public AjaxResult cancellation(@PathVariable Long orderId) {
        return AjaxResult.success(carCancellations.get(getRequiredDistUserId(),orderId));
    }

    @Operation(summary = "查询订单流程", description = "返回当前 App 用户指定订单的流程节点、当前进度和流程日志")
    @GetMapping("/{orderId}/flow")
    public AjaxResult flow(@PathVariable Long orderId) {
        Long distUserId = getRequiredDistUserId();
        return AjaxResult.success(carOrderService.getAppOrderFlow(distUserId, orderId));
    }

    @Operation(summary = "查询购车订单跨部门办理进度")
    @GetMapping("/{orderId}/department-tasks")
    public AjaxResult departmentTasks(@PathVariable Long orderId) {
        return AjaxResult.success(orderDepartmentTaskService.listOwnerOrderTasks(
            getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "车主本人确认最终购车费用", description = "按费用版本确认服务费、GPS费、购置税、保险费和上牌服务费，确认后才可支付尾款或首付差额。")
    @PostMapping("/{orderId}/actual-fees/confirm")
    public AjaxResult confirmActualFees(@PathVariable Long orderId,
                                        @Valid @RequestBody OrderFeeConfirmDTO dto) {
        purchaseFeeFinalizationService.confirmByOwner(getRequiredDistUserId(), orderId, dto.getFeeRevision());
        return AjaxResult.success();
    }

    @Operation(summary = "车主确认签约报价", description = "车主按报价版本核对五项费用和落地总价，确认后方可生成购车合同。")
    @PostMapping("/{orderId}/contract-fees/confirm")
    public AjaxResult confirmContractFees(@PathVariable Long orderId,
                                          @Valid @RequestBody OrderContractFeeConfirmDTO dto) {
        orderService.confirmContractFees(getRequiredDistUserId(), orderId, dto.getContractFeeRevision());
        return AjaxResult.success();
    }

    @Operation(summary = "查询交车确认资料", description = "车主仅能查看本人订单的当前交车资料和客户确认状态。")
    @GetMapping("/{orderId}/delivery")
    public AjaxResult delivery(@PathVariable Long orderId) {
        return AjaxResult.success(orderDeliveryService.getForOwner(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "确认已顺利提车", description = "客户确认后才正式完成订单交付并开放正式上牌办理。")
    @PostMapping("/{orderId}/delivery/confirm")
    public AjaxResult confirmDelivery(@PathVariable Long orderId) {
        orderDeliveryService.confirmByOwner(getRequiredDistUserId(), orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "退回交车资料整改", description = "客户填写交车问题后退回门店整改，不会完成订单交付。")
    @PostMapping("/{orderId}/delivery/reject")
    public AjaxResult rejectDelivery(@PathVariable Long orderId, @Valid @RequestBody OrderDeliveryRejectDTO dto) {
        orderDeliveryService.rejectByOwner(getRequiredDistUserId(), orderId, dto.getReason());
        return AjaxResult.success();
    }

    @Operation(summary = "预览交车资料", description = "仅订单客户可获取交车资料的短时预览地址。")
    @GetMapping("/{orderId}/delivery/materials/{materialId}/preview")
    public AjaxResult previewDeliveryMaterial(@PathVariable Long orderId, @PathVariable Long materialId) {
        return AjaxResult.success(orderDeliveryService.previewForOwner(getRequiredDistUserId(), orderId, materialId));
    }

    @Operation(summary = "查询当前月供抵扣明细", description = "兼容入口：返回当前 App 用户还款日最近的一笔有效贷款及其还款汇总、全部期次进度和完整还款记录。")
    @GetMapping("/repayment-detail/current")
    public AjaxResult getCurrentRepaymentDetail() {
        Long distUserId = getRequiredDistUserId();
        AppOrderRepaymentDetailVO detail = carOrderService.getCurrentRepaymentDetail(distUserId);
        return AjaxResult.success(detail);
    }

    @Operation(summary = "查询贷款还款与抵扣概览", description = "返回全部有效贷款，默认贷款为还款日最近的一笔；月供仅提供银行还款引导，不提供平台支付动作。")
    @GetMapping("/repayment-overview")
    public AjaxResult getRepaymentOverview() {
        AppRepaymentOverviewVO overview = carOrderService.getRepaymentOverview(getRequiredDistUserId());
        return AjaxResult.success(overview);
    }

    @Operation(summary = "查询订单还款详情", description = "返回当前 App 用户指定购车订单的还款汇总、全部期次进度和完整还款记录。")
    @GetMapping("/{orderId}/repayment-detail")
    public AjaxResult getRepaymentDetail(@PathVariable Long orderId) {
        Long distUserId = getRequiredDistUserId();
        AppOrderRepaymentDetailVO detail = carOrderService.getRepaymentDetail(distUserId, orderId);
        return AjaxResult.success(detail);
    }
}
