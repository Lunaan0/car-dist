package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 行驶证与车辆备案资料归档。 */
@Data
public class CarOrderLicenseArchiveDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    private String drivingLicenseNo;
    private String drivingLicenseUrl;
    private String registrationArchiveUrls;
}
