package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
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

    @Valid
    @NotNull(message = "层级分佣比例不能为空")
    private CommissionLevelRateDTO levelRates;
}
