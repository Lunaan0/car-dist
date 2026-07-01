package com.ruoyi.backend.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistOrder;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.service.IOrderService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
    public Result<DistOrder> create(@Validated @RequestBody CreateOrderDTO dto)
    {
        DistOrder order = orderService.createOrder(dto);
        return Result.success(order);
    }

    @PostMapping("/list")
    public Result<IPage<DistOrder>> list(@RequestBody OrderPageDTO pageDTO)
    {
        IPage<DistOrder> result = orderService.listPage(pageDTO);
        return Result.success(result);
    }

    @GetMapping("/{id}")
    public Result<OrderDetailVo> detail(@PathVariable Long id)
    {
        OrderDetailVo vo = orderService.getDetail(id);
        return Result.success(vo);
    }
}