package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 保险新增保单可关联的车辆订单选项；前端展示订单号，提交时使用内部订单主键。 */
@Data
public class InsurancePolicyOrderOptionVO {
    private Long orderId;
    private String orderNo;
    private String customerName;
    private String variantName;
}
