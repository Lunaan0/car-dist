package com.ruoyi.server.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "App 忘记密码短信验证参数")
public class AppPasswordResetVerifyDTO {
    @NotBlank(message = "手机号不能为空")
    @Schema(description = "接收验证码的手机号")
    private String phone;

    @NotBlank(message = "短信验证码不能为空")
    @Schema(description = "短信验证码")
    private String smsCode;
}
