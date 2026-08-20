package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/** 后台人工调整服务技师综合评分的请求参数。 */
@Data
public class ServiceTechnicianRatingUpdateDTO {

    @DecimalMin(value = "0.0", inclusive = true, message = "评分不能小于 0.0")
    @DecimalMax(value = "5.0", inclusive = true, message = "评分不能大于 5.0")
    @Digits(integer = 1, fraction = 1, message = "评分最多保留一位小数")
    private BigDecimal rating;

    @NotBlank(message = "调整原因不能为空")
    @Size(max = 500, message = "调整原因不能超过 500 个字符")
    private String reason;
}
