package com.ruoyi.backend.controller.app.saleman;

import com.ruoyi.backend.entity.dto.SalesmanOrderQueryDTO;
import com.ruoyi.backend.entity.dto.SalesmanAccessoryOrderProgressDTO;
import com.ruoyi.backend.service.SalesmanOrderService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 业务员端个人归属购车订单与配件订单查询接口。 */
@Tag(name = "SalesmanOrder", description = "App 业务员端个人归属订单查询接口")
@RestController
@RequestMapping("/app/salesman/orders")
@RequiredArgsConstructor
public class SalesmanOrderController {

    private final SalesmanOrderService salesmanOrderService;

    @Operation(summary = "查询本人负责的购车订单", description = "仅返回下单时关联到当前业务员的购车订单。")
    @GetMapping("/cars")
    public AjaxResult listCarOrders(@Valid SalesmanOrderQueryDTO queryDTO) {
        return AjaxResult.success(salesmanOrderService.listCarOrders(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本人负责的购车订单详情", description = "仅返回当前业务员负责订单的业务字段和已有流程日志，不包含预计完成或预计送货时间。")
    @GetMapping("/cars/{orderId}")
    public AjaxResult carOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(salesmanOrderService.getCarOrderDetail(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "查询本人分佣配件订单", description = "分页返回已经对当前业务员产生实际分佣的配件订单及今日、本月佣金统计。")
    @GetMapping("/accessories")
    public AjaxResult listAccessoryOrders(@Valid SalesmanOrderQueryDTO queryDTO) {
        return AjaxResult.success(salesmanOrderService.listAccessoryOrders(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本人分佣配件订单详情", description = "仅允许查看已经对当前业务员产生实际分佣的配件订单、商品明细和实际流程时间。")
    @GetMapping("/accessories/{orderId}")
    public AjaxResult accessoryOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(salesmanOrderService.getAccessoryOrderDetail(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "记录配件订单实际进度", description = "仅可记录付款、安装、完成等已发生节点；发货由已指派技师确认接单后推进。")
    @PostMapping("/accessories/{orderId}/progress")
    public AjaxResult recordAccessoryOrderProgress(@PathVariable Long orderId,
                                                    @Valid @RequestBody SalesmanAccessoryOrderProgressDTO progressDTO) {
        salesmanOrderService.recordAccessoryOrderProgress(getRequiredDistUserId(), orderId, progressDTO);
        return AjaxResult.success();
    }
}
