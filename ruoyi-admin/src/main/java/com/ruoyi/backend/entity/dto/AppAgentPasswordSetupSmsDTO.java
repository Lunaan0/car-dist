package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AppAgentPasswordSetupSmsDTO {
    @NotBlank(message = "设置密码凭证不能为空")
    private String setupToken;
}
