package com.ruoyi.server.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 移动 App 微信身份已完成手机号验证后的车主注册请求。 */
@Data
@Schema(description = "移动 App 微信车主注册请求")
public class AppWechatMobileRegisterDTO {
    @NotBlank(message = "注册凭证不能为空")
    private String registrationToken;
    @NotBlank(message = "密码不能为空")
    private String password;
    private String username;
}