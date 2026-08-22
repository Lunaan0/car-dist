package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class AppFreeCarDeliverDTO {
    @NotNull(message = "兑换申请不能为空")
    private Long redemptionId;
    @NotBlank(message = "核销码不能为空")
    @Pattern(regexp = "^[0-9]{6}$", message = "核销码必须为6位数字")
    private String code;
    @NotBlank(message = "VIN不能为空")
    @Pattern(regexp = "^[A-HJ-NPR-Za-hj-npr-z0-9]{17}$", message = "VIN格式不正确")
    private String vin;
    @NotBlank(message = "交付凭证不能为空")
    private String deliveryProofObjectKey;
}
