package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AppReferralRewardModeDTO {
    @NotBlank(message = "收益模式不能为空")
    private String mode;
    @NotNull(message = "方案版本不能为空")
    private Integer expectedRevision;
}
