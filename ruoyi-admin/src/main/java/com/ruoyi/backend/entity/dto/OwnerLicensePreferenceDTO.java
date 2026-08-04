package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 车主确认上牌办理方式。 */
@Data
public class OwnerLicensePreferenceDTO {
    @NotBlank(message = "上牌办理方式不能为空")
    private String handlingMode;

    @NotBlank(message = "上牌城市不能为空")
    private String registrationCity;
}
