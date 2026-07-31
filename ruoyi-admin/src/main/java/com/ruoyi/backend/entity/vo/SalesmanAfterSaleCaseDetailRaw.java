package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/**
 * 业务员端售后案件详情的原始关联数据。
 *
 * <p>此对象只将已有表记录按关联关系放在同一响应中，不计算距离、剩余天数、状态文案或页面展示字段。</p>
 */
@Data
public class SalesmanAfterSaleCaseDetailRaw {

    private SalesmanAfterSaleCaseVO afterSaleCase;

    private List<SalesmanAfterSaleCaseEventVO> afterSaleCaseEvents;

    private SalesmanCarOrderVO carOrder;

    private SalesmanAfterSaleCustomerRaw customer;

    private AppMaintenanceVO.OrderListItemVO maintenanceOrder;

    private SalesmanAfterSaleRescueOrderVO rescueOrder;
}
