package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 购车订单落地费用确认。三个字段允许由不同部门分次写入。
 */
@Data
public class OrderActualFeeUpdateDTO {

    @NotNull(message = "订单ID不能为空")
    private Long orderId;

    @Min(value = 0, message = "购置税不能小于0")
    @Max(value = 1_000_000_000L, message = "购置税不能超过1000万元")
    private Long purchaseTaxCents;

    @Min(value = 0, message = "保险费不能小于0")
    @Max(value = 1_000_000_000L, message = "保险费不能超过1000万元")
    private Long insuranceCents;

    @Min(value = 0, message = "上牌服务费不能小于0")
    @Max(value = 1_000_000_000L, message = "上牌服务费不能超过1000万元")
    private Long licenseFeeCents;
}
