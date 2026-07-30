package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CommissionBusinessRuleDTO {

    @NotBlank(message = "业务类型不能为空")
    private String businessType;

    @NotBlank(message = "业务名称不能为空")
    private String businessName;

    @NotNull(message = "业务规则启用状态不能为空")
    private Boolean enabled;

    /**
     * 新车订单创建时给予业务员的固定奖励，单位为分。
     *
     * <p>该字段只对 {@code new_car} 生效。奖励金额会在订单创建时写入财务台账快照，
     * 后续修改规则不会影响已下单订单的取消冲正金额。</p>
     */
    @Min(value = 0, message = "下单业务员奖励不能小于0")
    private Long salesmanOrderRewardCents;

    @Valid
    @NotNull(message = "层级分佣比例不能为空")
    private CommissionLevelRateDTO levelRates;
}
