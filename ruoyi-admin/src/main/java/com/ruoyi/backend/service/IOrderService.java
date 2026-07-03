package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;

public interface IOrderService
{
    CarOrder createOrder(CreateOrderDTO dto);

    IPage<CarOrder> listPage(OrderPageDTO pageDTO);

    OrderDetailVo getDetail(Long id);
}