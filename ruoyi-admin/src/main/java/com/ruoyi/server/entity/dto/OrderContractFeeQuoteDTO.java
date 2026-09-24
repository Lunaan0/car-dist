package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 领取或修正新订单签约报价；五项金额均为整数分，明确的零元有效。 */
@Data
public class OrderContractFeeQuoteDTO {
    @NotNull(message = "签约报价版本不能为空")
    @Min(value = 0, message = "签约报价版本不合法")
    private Long contractFeeRevision;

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
}
