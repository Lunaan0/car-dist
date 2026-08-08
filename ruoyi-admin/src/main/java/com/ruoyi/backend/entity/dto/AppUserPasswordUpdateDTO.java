package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * App 当前用户修改登录密码参数。
 *
 * <p>旧密码用于确认当前操作者确实掌握账号凭据；新密码只在服务端完成校验和 BCrypt 加密，
 * 不会写入日志或作为接口结果返回。</p>
 */
@Data
@Schema(description = "App 当前用户修改登录密码参数")
public class AppUserPasswordUpdateDTO {

    @NotBlank(message = "旧密码不能为空")
    @Schema(description = "当前登录密码")
    private String oldPassword;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 20, message = "新密码长度必须在6到20位之间")
    @Schema(description = "新登录密码，长度为6到20位")
    private String newPassword;
}
