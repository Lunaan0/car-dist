package com.ruoyi.server.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "App 登录请求")
public class AppLoginDTO {

    @Schema(description = "微信小程序登录 code；传入时走微信登录流程", example = "081234abcd")
    private String code;

    @Schema(description = "手机号密码登录账号；兼容旧前端字段，建议新请求使用 phone", example = "13800138000")
    private String username;

    @Schema(description = "手机号密码登录手机号；优先级高于 username，兼容前端逐步切换字段名", example = "13800138000")
    private String phone;

    @Schema(description = "账号密码登录密码", example = "123456")
    private String password;

    @Schema(description = "登录方式：WECHAT微信登录，PASSWORD手机号密码登录；与 loginType 等价", example = "PASSWORD")
    private String type;

    @Schema(description = "登录来源标识，PASSWORD 表示账号密码登录，WECHAT 表示微信登录；后端也会根据字段自动识别", example = "PASSWORD")
    private String loginType;

    @Schema(description = "微信登录渠道：MINI_PROGRAM 或 MOBILE_APP；不传时保持小程序兼容")
    private String wechatChannel;

    @Schema(description = "客户端类型：USER 用户端，SALESMAN 业务员端；未传时按 USER 处理，防止用户端登录组织账号", example = "USER")
    private String clientType;

    @Schema(description = "移动 App 微信资料授权返回的昵称提示；仅作为可选兜底，服务端优先使用微信 OAuth 资料", example = "微信用户")
    private String wechatNickname;

    @Schema(description = "移动 App 微信资料授权返回的头像 URL 提示；仅接受与登录 openid 匹配的资料，服务端不会持久化临时 URL")
    private String wechatAvatarUrl;

    @Schema(description = "移动 App 微信资料授权返回的 openId 提示，用于防止把其他微信资料注入当前登录")
    private String wechatOpenid;
}
