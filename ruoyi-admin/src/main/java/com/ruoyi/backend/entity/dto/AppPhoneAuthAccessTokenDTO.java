package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "App 号码认证取号请求")
public class AppPhoneAuthAccessTokenDTO {

    @NotBlank(message = "accessToken不能为空")
    @Schema(description = "阿里云号码认证 accessToken", requiredMode = Schema.RequiredMode.REQUIRED)
    private String accessToken;
}
