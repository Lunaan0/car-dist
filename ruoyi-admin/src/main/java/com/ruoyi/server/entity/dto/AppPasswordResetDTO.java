package com.ruoyi.server.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "App 忘记密码重置参数")
public class AppPasswordResetDTO {
    @NotBlank(message = "重置凭证不能为空")
    @Schema(description = "短信验证成功后签发的一次性重置凭证")
    private String resetToken;

    @NotNull(message = "请选择要重置的账号")
    @Schema(description = "本次要重置的账号 ID")
    private Long userId;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 20, message = "新密码长度必须在6到20位之间")
    @Schema(description = "新密码，长度为6到20位")
    private String newPassword;

    @NotBlank(message = "请确认新密码")
    @Schema(description = "确认新密码")
    private String confirmPassword;
}
