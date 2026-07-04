package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class OrderServiceFeeUpdateDTO {

    @NotNull(message = "订单ID不能为空")
    private Long id;

    @NotNull(message = "交付服务费不能为空")
    @Min(value = 0, message = "交付服务费不能小于0")
    private Long serviceFee;

    @NotBlank(message = "交付服务费结算状态不能为空")
    private String serviceFeeStatus;
}
