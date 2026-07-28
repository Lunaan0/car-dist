package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 配件订单取消参数，取消原因必须由用户明确填写。 */
@Data
public class AccessoryOrderCancelDTO {
    @NotBlank(message = "请填写取消原因")
    @Size(min = 2, max = 200, message = "取消原因长度需为 2 到 200 个字符")
    private String reason;
}
