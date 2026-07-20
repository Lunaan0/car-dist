package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreateOrderDTO
{
    @NotNull(message = "请选择车型配置")
    private Long variantId;

    /** 所选销售套餐；为空时按裸车版本下单。 */
    private Long packageId;

    /** 贷款订单必填；全款订单必须为空或为 0，具体组合规则由订单服务统一校验。 */
    private Integer downPaymentRatio;

    /** 贷款订单必填；全款订单必须为空或为 0，避免 DTO 层的无条件校验误伤全款流程。 */
    private Integer loanYears;
    private String paymentType;

    private Long storeId;

    private String vehicleColor;
}
