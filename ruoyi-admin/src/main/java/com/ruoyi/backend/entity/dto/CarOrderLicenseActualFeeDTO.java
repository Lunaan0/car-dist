package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 牌证部门按订单登记购置税和上牌服务费最终实额。 */
@Data
public class CarOrderLicenseActualFeeDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;

    @NotNull(message = "购置税实缴金额不能为空")
    @Min(value = 0, message = "购置税实缴金额不能小于0")
    @Max(value = 1_000_000_000L, message = "购置税实缴金额不能超过1000万元")
    private Long purchaseTaxCents;

    @NotNull(message = "上牌服务费实收金额不能为空")
    @Min(value = 0, message = "上牌服务费实收金额不能小于0")
    @Max(value = 1_000_000_000L, message = "上牌服务费实收金额不能超过1000万元")
    private Long licenseFeeCents;
}
