package com.ruoyi.server.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 验证手机号后绑定移动 App 微信身份。 */
@Data
@Schema(description = "移动 App 微信手机号绑定请求")
public class AppWechatMobileCompleteDTO {
    @NotBlank(message = "待绑定凭证不能为空")
    private String pendingAuthToken;
    @NotBlank(message = "手机号不能为空")
    private String phone;

    @Schema(description = "手机号区号：86/852/853/886；空默认 86。非 86 区号不发短信、无需验证码", example = "852")
    private String phoneRegion;

    @Schema(description = "短信验证码；仅内地 86 区号必填", example = "123456")
    private String smsCode;
}
