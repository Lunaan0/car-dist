package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 客户取消购车订单时填写的原因，作为提成冲正的审计依据。 */
@Data
public class CarOrderCancelDTO {

    @NotBlank(message = "取消原因不能为空")
    @Size(max = 255, message = "取消原因不能超过255个字符")
    private String reason;
}
