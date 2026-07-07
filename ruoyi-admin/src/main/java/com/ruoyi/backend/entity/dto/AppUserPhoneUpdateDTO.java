package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "App 用户手机号修改请求")
public class AppUserPhoneUpdateDTO {

    @NotBlank(message = "手机号不能为空")
    @Schema(description = "新的手机号", example = "13800138000", requiredMode = Schema.RequiredMode.REQUIRED)
    private String phone;
}
