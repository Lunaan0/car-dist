package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 临牌未完成时的强制交车放行，必须保留审计原因。 */
@Data
public class CarOrderLicenseForceDeliveryDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    @NotBlank(message = "强制放行原因不能为空")
    private String reason;
}
