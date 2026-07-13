package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "微信小程序注册请求")
public class AppRegisterDTO {

    @NotBlank(message = "openid不能为空")
    @Schema(description = "微信 openid", example = "oUpF8uMuAJO_M2pxb1Q9zNjWeS6o", requiredMode = Schema.RequiredMode.REQUIRED)
    private String openid;

    @Schema(description = "手机号，使用短信验证码注册时必填", example = "13800138000")
    private String phone;

    @NotBlank(message = "密码不能为空")
    @Schema(description = "App 登录密码，注册后加密保存到 dist_user.password", example = "123456", requiredMode = Schema.RequiredMode.REQUIRED)
    private String password;

    @Schema(description = "短信验证码，未使用号码认证时必填", example = "123456")
    private String smsCode;

    @Schema(description = "阿里云号码认证 accessToken，使用号码认证注册时传入")
    private String phoneAuthAccessToken;

    @Schema(description = "用户昵称", example = "张三")
    private String username;

    @Schema(description = "头像地址", example = "https://example.com/avatar.png")
    private String avatar;

    @Schema(description = "推荐人分销用户 ID", example = "8")
    private Long referrerId;
}
