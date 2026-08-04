package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 后台重置分销用户 App 登录密码请求。
 *
 * <p>确认密码由服务层再次比对，避免调用方绕过前端二次输入后直接修改凭据。</p>
 */
@Data
public class DistUserPasswordResetDTO {

    @NotNull(message = "分销用户ID不能为空")
    private Long id;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 20, message = "新密码长度必须在6到20位之间")
    private String password;

    @NotBlank(message = "确认密码不能为空")
    private String confirmPassword;
}
