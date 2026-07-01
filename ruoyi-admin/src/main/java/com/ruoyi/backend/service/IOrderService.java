package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistOrder;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;

public interface IOrderService
{
    DistOrder createOrder(CreateOrderDTO dto);

    IPage<DistOrder> listPage(OrderPageDTO pageDTO);

    OrderDetailVo getDetail(Long id);
}