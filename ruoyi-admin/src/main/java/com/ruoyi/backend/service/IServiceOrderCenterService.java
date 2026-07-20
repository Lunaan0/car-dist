package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ServiceOrderPageDTO;
import com.ruoyi.backend.entity.vo.ServiceOrderVO;

/** 为配件、充电、维保和救援提供统一的后台订单查询入口。 */
public interface IServiceOrderCenterService {
    IPage<ServiceOrderVO> list(ServiceOrderPageDTO query);
    ServiceOrderVO getDetail(String orderType, Long id);

    /**
     * 逻辑删除已结束的订单。删除后订单不再出现在常规查询中，但仍保留在数据库用于审计和对账。
     */
    void softDelete(String orderType, Long id);
}
