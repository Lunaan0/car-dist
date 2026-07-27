package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** App 用户取消维保或救援订单时提交的原因。 */
@Data
public class ServiceOrderCancelDTO {

    @NotBlank(message = "取消原因不能为空")
    @Size(max = 255, message = "取消原因不能超过255个字符")
    private String reason;
}
