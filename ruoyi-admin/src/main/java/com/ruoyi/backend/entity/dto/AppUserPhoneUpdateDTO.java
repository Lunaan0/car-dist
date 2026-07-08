package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "App 用户手机号修改请求")
public class AppUserPhoneUpdateDTO {

    @Schema(description = "新的手机号，使用短信验证码改绑时必填", example = "13800138000")
    private String phone;

    @Schema(description = "短信验证码，未使用号码认证时必填", example = "123456")
    private String smsCode;

    @Schema(description = "阿里云号码认证 accessToken，使用号码认证改绑时传入")
    private String phoneAuthAccessToken;
}
