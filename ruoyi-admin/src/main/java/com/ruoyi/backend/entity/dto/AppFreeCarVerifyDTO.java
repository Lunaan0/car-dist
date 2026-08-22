package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class AppFreeCarVerifyDTO {
    @NotBlank(message = "核销码不能为空")
    @Pattern(regexp = "^[0-9]{6}$", message = "核销码必须为6位数字")
    private String code;
}
