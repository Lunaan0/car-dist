package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AppLoginSelectDTO {
    @NotBlank(message = "登录选择凭证不能为空") private String loginChallengeToken;
    @NotNull(message = "请选择登录账号") private Long userId;
    /** 旧客户端兼容字段；服务端不再依赖客户端重复提交密码。 */
    private String password;
}
