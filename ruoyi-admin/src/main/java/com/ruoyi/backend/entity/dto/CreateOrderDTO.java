package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreateOrderDTO
{
    @NotNull(message = "请选择车型配置")
    private Long variantId;

//    @NotNull(message = "首付比例不能为空")
    private Integer downPaymentRatio;

//    @NotNull(message = "贷款年限不能为空")
    private Integer loanYears;
    private String paymentType;

    private Long storeId;

    private String vehicleColor;
}
