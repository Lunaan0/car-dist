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

    @NotBlank(message = "手机号不能为空")
    @Schema(description = "手机号", example = "13800138000", requiredMode = Schema.RequiredMode.REQUIRED)
    private String phone;

    @Schema(description = "用户昵称", example = "张三")
    private String username;

    @Schema(description = "头像地址", example = "https://example.com/avatar.png")
    private String avatar;

    @Schema(description = "推荐人分销用户 ID", example = "8")
    private Long referrerId;
}
