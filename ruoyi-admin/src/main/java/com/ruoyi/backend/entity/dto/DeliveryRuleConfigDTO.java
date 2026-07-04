package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DeliveryRuleConfigDTO {

    @NotNull(message = "交付费独立结算开关不能为空")
    private Boolean independentEnabled;

    @NotNull(message = "正式员工优先承接开关不能为空")
    private Boolean employeePriorityEnabled;
}
