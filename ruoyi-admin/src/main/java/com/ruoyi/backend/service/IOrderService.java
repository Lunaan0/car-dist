package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;

public interface IOrderService
{
    CarOrder createOrder(CreateOrderDTO dto);

    IPage<OrderManagePageVo> listPage(OrderPageDTO pageDTO);

    OrderDetailVo getDetail(Long id);

    void updateServiceFee(OrderServiceFeeUpdateDTO dto);
}
