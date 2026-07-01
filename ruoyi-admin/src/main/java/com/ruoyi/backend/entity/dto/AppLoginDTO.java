package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AppLoginDTO {
    @NotBlank(message = "code不能为空")
    private String code;
}
