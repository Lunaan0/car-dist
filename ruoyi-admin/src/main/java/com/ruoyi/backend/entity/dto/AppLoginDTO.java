package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "微信小程序登录请求")
public class AppLoginDTO {

    @NotBlank(message = "code不能为空")
    @Schema(description = "微信小程序登录 code", example = "081234abcd", requiredMode = Schema.RequiredMode.REQUIRED)
    private String code;
}
