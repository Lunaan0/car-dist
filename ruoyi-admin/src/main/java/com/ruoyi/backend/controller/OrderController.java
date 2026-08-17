package com.ruoyi.backend.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.dto.OrderPaymentConfirmDTO;
import com.ruoyi.backend.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.backend.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.backend.entity.dto.OrderDeliveryConfirmDTO;
import com.ruoyi.backend.entity.dto.OrderDepositAmountUpdateDTO;
import com.ruoyi.backend.entity.dto.OrderFinalFeeSaveDTO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.entity.vo.OrderDeliveryEmployeeOptionVO;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;
import com.ruoyi.backend.service.IOrderService;
import com.ruoyi.backend.service.OrderDepartmentTaskService;
import com.ruoyi.backend.entity.domain.OrderDepartmentTask;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/order")
@RequiredArgsConstructor
public class OrderController
{
    private final IOrderService orderService;
    private final OrderDepartmentTaskService orderDepartmentTaskService;

    @PreAuthorize("@ss.hasPermi('order:list')")
    @PostMapping("/list")
    public Result<IPage<OrderManagePageVo>> list(@RequestBody OrderPageDTO pageDTO)
    {
        IPage<OrderManagePageVo> result = orderService.listPage(pageDTO);
        return Result.success(result);
    }

    @PreAuthorize("@ss.hasPermi('order:query')")
    @GetMapping("/{id}")
    public Result<OrderDetailVo> detail(@PathVariable Long id)
    {
        OrderDetailVo vo = orderService.getDetail(id);
        return Result.success(vo);
    }

    @PreAuthorize("@ss.hasPermi('order:query')")
    @GetMapping("/{id}/department-tasks")
    public Result<List<OrderDepartmentTask>> departmentTasks(@PathVariable Long id)
    {
        return Result.success(orderDepartmentTaskService.listAdminOrderTasks(id));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单领取", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/claim")
    public Result<Void> claim(@PathVariable Long id)
    {
        orderService.claimOrder(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单交付服务费", businessType = BusinessType.UPDATE)
    @PutMapping("/service-fee")
    public Result<Void> updateServiceFee(@Validated @RequestBody OrderServiceFeeUpdateDTO dto) {
        orderService.updateServiceFee(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单落地费用", businessType = BusinessType.UPDATE)
    @PutMapping("/actual-fees")
    public Result<Void> updateActualFees(@Validated @RequestBody OrderActualFeeUpdateDTO dto) {
        orderService.updateActualFees(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "保存新车订单最终费用", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/final-fees")
    public Result<OrderDetailVo> saveFinalFees(@PathVariable Long id,
                                               @Validated @RequestBody OrderFinalFeeSaveDTO dto) {
        return Result.success(orderService.saveFinalFees(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "确认新车订单最终费用", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/final-fees/confirm")
    public Result<OrderDetailVo> confirmFinalFees(@PathVariable Long id,
                                                  @Validated @RequestBody OrderFinalFeeSaveDTO dto) {
        return Result.success(orderService.confirmFinalFees(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单定金确认", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/deposit-amount")
    public Result<Void> updateDepositAmount(@PathVariable Long id,
                                            @Validated @RequestBody OrderDepositAmountUpdateDTO dto) {
        dto.setId(id);
        orderService.updateDepositAmount(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单确认收款", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/payment/confirm")
    public Result<Void> confirmPayment(@PathVariable Long id, @Validated @RequestBody OrderPaymentConfirmDTO dto) {
        dto.setId(id);
        orderService.confirmPayment(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单分配实车", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/vehicle/allocate")
    public Result<Void> allocateVehicle(@PathVariable Long id) {
        orderService.allocateVehicle(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单确认交付", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/delivery")
    public Result<Void> confirmDelivery(@PathVariable Long id, @Validated @RequestBody OrderDeliveryConfirmDTO dto) {
        orderService.confirmDelivery(id, dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @GetMapping("/{id}/delivery-employees")
    public Result<List<OrderDeliveryEmployeeOptionVO>> deliveryEmployees(@PathVariable Long id) {
        return Result.success(orderService.listDeliveryEmployeeOptions(id));
    }
}
