package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 仅后台成本维护接口返回的订单内部成本快照。 */
@Data
public class OrderCostSnapshotVO {
    private Long orderId;
    private Long feeRevision;
    private Long vehicleCostCents;
    private Long licenseCostCents;
    private Long gpsCostCents;
    private Long customerServiceCostCents;
    private Long insuranceCostCents;
    private Boolean costSnapshotComplete;
}
