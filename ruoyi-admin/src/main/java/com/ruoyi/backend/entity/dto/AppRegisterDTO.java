package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AppRegisterDTO {
    @NotBlank(message = "openid不能为空")
    private String openid;

    @NotBlank(message = "手机号不能为空")
    private String phone;

    private String username;
    private String avatar;
    private Long referrerId;
}
