package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 后台在购车订单支付前维护的五项直接成本快照，金额单位为分。 */
@Data
public class OrderCostSnapshotSaveDTO {
    @NotNull(message = "费用版本不能为空")
    @Min(value = 0, message = "费用版本不能小于0")
    private Long feeRevision;
    @Min(0) @Max(1_000_000_000L)
    private Long vehicleCostCents;
    @Min(0) @Max(1_000_000_000L)
    private Long licenseCostCents;
    @Min(0) @Max(1_000_000_000L)
    private Long gpsCostCents;
    @Min(0) @Max(1_000_000_000L)
    private Long customerServiceCostCents;
    @Min(0) @Max(1_000_000_000L)
    private Long insuranceCostCents;
}
