package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 分销订单表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface ICarOrderService extends IService<CarOrder> {

    AppOrderRepaymentDetailVO getRepaymentDetail(Long distUserId, Long orderId);
}
