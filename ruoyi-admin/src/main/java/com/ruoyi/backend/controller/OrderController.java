package com.ruoyi.backend.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.dto.OrderPaymentConfirmDTO;
import com.ruoyi.backend.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.backend.entity.dto.OrderDeliveryConfirmDTO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;
import com.ruoyi.backend.service.IOrderService;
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

@RestController
@RequestMapping("/order")
@RequiredArgsConstructor
public class OrderController
{
    private final IOrderService orderService;

    @Log(title = "新车订单", businessType = BusinessType.INSERT)
    @PostMapping("/create")
    public Result<CarOrder> create(@Validated @RequestBody CreateOrderDTO dto) {
        CarOrder order = orderService.createOrder(dto);
        return Result.success(order);
    }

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
    @Log(title = "新车订单确认收款", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/payment/confirm")
    public Result<Void> confirmPayment(@PathVariable Long id, @Validated @RequestBody OrderPaymentConfirmDTO dto) {
        dto.setId(id);
        orderService.confirmPayment(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单确认交付", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/delivery")
    public Result<Void> confirmDelivery(@PathVariable Long id, @Validated @RequestBody OrderDeliveryConfirmDTO dto) {
        orderService.confirmDelivery(id, dto);
        return Result.success();
    }
}
