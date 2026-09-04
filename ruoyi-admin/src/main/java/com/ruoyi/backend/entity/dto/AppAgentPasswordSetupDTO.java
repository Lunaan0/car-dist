package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AppAgentPasswordSetupDTO {
    private String setupToken;
    @NotBlank(message = "短信验证码不能为空")
    private String smsCode;
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 20, message = "新密码长度必须在6到20位之间")
    private String password;
    @NotBlank(message = "确认密码不能为空")
    private String confirmPassword;
}
