package com.ruoyi.backend.entity.vo;

import lombok.Data;

/**
 * 保险新增保单可关联的车辆订单选项。
 *
 * <p>保险字段来自车主下单时保存的快照，而不是当前产品配置。这样即使产品后续改名、调价或停用，
 * 保险专员创建保单时仍能看到并带入客户确认订单时的原始选择。</p>
 */
@Data
public class InsurancePolicyOrderOptionVO {
    private Long orderId;
    private String orderNo;
    private String customerName;
    private String variantName;
    private Long productId;
    private String insurerName;
    private String productName;
    private String insuranceType;
    /** 下单报价保费，单位为分。 */
    private Long premiumCents;
}
