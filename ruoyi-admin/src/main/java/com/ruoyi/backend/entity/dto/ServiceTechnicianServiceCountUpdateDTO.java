package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台人工调整服务技师累计服务订单数的请求参数。 */
@Data
public class ServiceTechnicianServiceCountUpdateDTO {

    @NotNull(message = "累计服务数不能为空")
    @Min(value = 0, message = "累计服务数不能小于 0")
    private Integer serviceCount;

    @NotBlank(message = "调整原因不能为空")
    @Size(max = 500, message = "调整原因不能超过 500 个字符")
    private String reason;
}
