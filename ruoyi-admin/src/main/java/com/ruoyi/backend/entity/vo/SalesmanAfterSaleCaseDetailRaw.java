package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistAfterSaleCaseEvent;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import lombok.Data;

import java.util.List;

/**
 * 业务员端售后案件详情的原始关联数据。
 *
 * <p>此对象只将已有表记录按关联关系放在同一响应中，不计算距离、剩余天数、状态文案或页面展示字段。</p>
 */
@Data
public class SalesmanAfterSaleCaseDetailRaw {

    private DistAfterSaleCase afterSaleCase;

    private List<DistAfterSaleCaseEvent> afterSaleCaseEvents;

    private CarOrder carOrder;

    private SalesmanAfterSaleCustomerRaw customer;

    private DistMaintenanceOrder maintenanceOrder;

    private DistRescueOrder rescueOrder;
}
