package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 当前业务员按配件订单汇总后的实际佣金投影，金额单位为分。 */
@Data
public class SalesmanAccessoryOrderCommissionVO {
    private Long orderId;
    private Long commissionAmountCents;
}
