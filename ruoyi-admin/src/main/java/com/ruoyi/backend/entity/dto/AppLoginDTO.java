package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "App 登录请求")
public class AppLoginDTO {

    @Schema(description = "微信小程序登录 code；传入时走微信登录流程", example = "081234abcd")
    private String code;

    @Schema(description = "账号密码登录账号，可传后台账号或已绑定的手机号", example = "13800138000")
    private String username;

    @Schema(description = "账号密码登录密码", example = "123456")
    private String password;

    @Schema(description = "登录来源标识，PASSWORD 表示账号密码登录，WECHAT 表示微信登录；后端也会根据字段自动识别", example = "PASSWORD")
    private String loginType;
}
