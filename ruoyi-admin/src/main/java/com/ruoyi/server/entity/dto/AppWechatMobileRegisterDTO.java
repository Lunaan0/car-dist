package com.ruoyi.server.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 移动 App 微信身份已完成手机号验证后的实名车主注册请求。 */
@Data
@Schema(description = "移动 App 微信车主实名注册请求；姓名和身份证号通过 HTTPS 传输，响应只返回脱敏资料")
public class AppWechatMobileRegisterDTO {
    @NotBlank(message = "注册凭证不能为空")
    private String registrationToken;
    @NotBlank(message = "密码不能为空")
    private String password;

    @NotBlank(message = "真实姓名不能为空")
    @Schema(description = "真实姓名，服务端校验后保存", example = "张三", requiredMode = Schema.RequiredMode.REQUIRED)
    private String realName;

    @NotBlank(message = "身份证号不能为空")
    @Schema(description = "18 位居民身份证号，服务端校验校验位后保存", example = "110105194912310038", requiredMode = Schema.RequiredMode.REQUIRED)
    private String idCardNo;

    @Schema(description = "推荐人推荐码，可选；服务端会校验推荐码并建立推荐关系", example = "LCABC123")
    private String promotionCode;

    @Schema(description = "历史兼容字段，不再作为实名资料；新客户端不要传")
    private String username;
}
