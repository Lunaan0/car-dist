package com.ruoyi.backend.controller.app.store;

import com.ruoyi.backend.entity.dto.SalesmanOrderQueryDTO;
import com.ruoyi.backend.entity.dto.StoreAccessoryOrderAssignDTO;
import com.ruoyi.backend.service.SalesmanOrderService;
import com.ruoyi.backend.entity.dto.StoreServiceOrderQueryDTO;
import com.ruoyi.backend.service.StoreOrderCenterService;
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

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店端订单接口：查看本门店全量订单，区别于业务员端的个人归属订单。 */
@Tag(name = "StoreOrder", description = "App 门店端订单查询接口")
@RestController
@RequestMapping("/app/store/orders")
@RequiredArgsConstructor
public class StoreOrderController {

    private final SalesmanOrderService salesmanOrderService;
    private final StoreOrderCenterService storeOrderCenterService;

    @Operation(summary = "查询本门店购车订单", description = "仅门店账号可查询当前绑定门店的全部购车订单。")
    @GetMapping("/cars")
    public AjaxResult listCarOrders(@Valid SalesmanOrderQueryDTO queryDTO) {
        return AjaxResult.success(salesmanOrderService.listCarOrdersForStore(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本门店购车订单详情", description = "仅返回当前绑定门店内的购车订单详情。")
    @GetMapping("/cars/{orderId}")
    public AjaxResult carOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(salesmanOrderService.getCarOrderDetailForStore(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "查询本门店配件订单", description = "仅门店账号可查询当前绑定门店的全部配件订单。")
    @GetMapping("/accessories")
    public AjaxResult listAccessoryOrders(@Valid SalesmanOrderQueryDTO queryDTO) {
        return AjaxResult.success(salesmanOrderService.listAccessoryOrdersForStore(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本门店配件订单详情", description = "仅返回当前绑定门店内的配件订单详情。")
    @GetMapping("/accessories/{orderId}")
    public AjaxResult accessoryOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(salesmanOrderService.getAccessoryOrderDetailForStore(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "分配未归属配件订单", description = "仅可将当前门店尚未归属业务员的配件订单分配给本门店有效业务员。")
    @PostMapping("/accessories/{orderId}/assign")
    public AjaxResult assignAccessoryOrder(@PathVariable Long orderId,
                                            @Valid @RequestBody StoreAccessoryOrderAssignDTO assignDTO) {
        salesmanOrderService.assignUnassignedAccessoryOrderForStore(getRequiredDistUserId(), orderId, assignDTO);
        return AjaxResult.success();
    }

//    @PostMapping("/accessories/{orderId}/cancel")
//    public AjaxResult cancelAccessoryOrder(@PathVariable Long orderId) {
//        salesmanOrderService.cancelAccessoryOrderForStore(getRequiredDistUserId(), orderId);
//        return AjaxResult.success();
//    }

    @Operation(summary = "取消本门店配件订单", description = "仅允许取消本门店尚未付款的配件订单。")
    @PostMapping("/accessories/{orderId}/cancel")
    public AjaxResult cancelAccessoryOrder(@PathVariable Long orderId) {
        salesmanOrderService.cancelAccessoryOrderForStore(getRequiredDistUserId(), orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "查询本门店售后工单", description = "仅返回关联到当前门店购车订单的售后工单，支持分页、关键词和工单状态筛选。")
    @GetMapping("/after-sales")
    public AjaxResult listAfterSaleCases(@Valid StoreServiceOrderQueryDTO queryDTO) {
        return AjaxResult.success(storeOrderCenterService.listAfterSaleCases(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本门店售后工单详情", description = "返回售后案件及关联购车订单、客户、执行工单和事件的原始记录；仅可查询当前门店归属购车订单下的案件。")
    @GetMapping("/after-sales/{caseId}")
    public AjaxResult afterSaleCaseDetail(@PathVariable Long caseId) {
        return AjaxResult.success(storeOrderCenterService.getAfterSaleCaseDetail(getRequiredDistUserId(), caseId));
    }

    @Operation(summary = "查询本门店救援工单", description = "仅返回已指派给当前门店技师的救援工单，支持分页、关键词和工单状态筛选。")
    @GetMapping("/rescue")
    public AjaxResult listRescueOrders(@Valid StoreServiceOrderQueryDTO queryDTO) {
        return AjaxResult.success(storeOrderCenterService.listRescueOrders(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本门店救援工单详情", description = "返回救援订单、进度记录、客户和已指派技师的原始记录；仅可查询已指派给当前门店技师的工单。")
    @GetMapping("/rescue/{orderId}")
    public AjaxResult rescueOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(storeOrderCenterService.getRescueOrderDetail(getRequiredDistUserId(), orderId));
    }
}
