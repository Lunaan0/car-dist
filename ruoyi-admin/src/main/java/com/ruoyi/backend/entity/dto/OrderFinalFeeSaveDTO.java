package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 后台统一维护购车订单最终费用。
 *
 * <p>所有金额均使用整数分。客户服务费与员工交付费虽然都包含“服务费”字样，
 * 但前者计入车主应付金额，后者只用于交车员工收益结算，二者不能互相覆盖。</p>
 */
@Data
public class OrderFinalFeeSaveDTO {

    @NotNull(message = "费用版本不能为空")
    @Min(value = 0, message = "费用版本不能小于0")
    private Long feeRevision;

    @NotNull(message = "客户服务费不能为空")
    @Min(value = 0, message = "客户服务费不能小于0")
    @Max(value = 1_000_000_000L, message = "客户服务费不能超过1000万元")
    private Long customerServiceFeeCents;

    @NotNull(message = "GPS费不能为空")
    @Min(value = 0, message = "GPS费不能小于0")
    @Max(value = 1_000_000_000L, message = "GPS费不能超过1000万元")
    private Long gpsFeeCents;

    @NotNull(message = "购置税不能为空")
    @Min(value = 0, message = "购置税不能小于0")
    @Max(value = 1_000_000_000L, message = "购置税不能超过1000万元")
    private Long purchaseTaxCents;

    @NotNull(message = "保险费不能为空")
    @Min(value = 0, message = "保险费不能小于0")
    @Max(value = 1_000_000_000L, message = "保险费不能超过1000万元")
    private Long insuranceCents;

    @NotNull(message = "上牌服务费不能为空")
    @Min(value = 0, message = "上牌服务费不能小于0")
    @Max(value = 1_000_000_000L, message = "上牌服务费不能超过1000万元")
    private Long licenseFeeCents;

    @NotNull(message = "员工交付费不能为空")
    @Min(value = 0, message = "员工交付费不能小于0")
    @Max(value = 1_000_000_000L, message = "员工交付费不能超过1000万元")
    private Long employeeDeliveryFeeCents;

    @NotBlank(message = "员工交付费结算状态不能为空")
    private String employeeDeliveryFeeStatus;
}
