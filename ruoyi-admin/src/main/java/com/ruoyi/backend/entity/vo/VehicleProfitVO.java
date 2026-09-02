package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class VehicleProfitVO {
    private Long carOrderId;
    private Long vehicleId;
    private Long revenueCents;
    private Long costCents;
    private Long businessTaxCents;
    private Long commissionExpenseCents;
    private Long passThroughCents;
    private Long grossProfitCents;
    private Long payoutExpenseCents;
    private Long netProfitCents;
    private Long marginBaseCents;
    private BigDecimal grossMarginRate;
    private BigDecimal netMarginRate;
    private Boolean complete;
    private List<ProfitItemVO> items;
}
