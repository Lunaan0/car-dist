package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 行驶证与车辆备案资料归档。 */
@Data
public class CarOrderLicenseArchiveDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    @NotBlank(message = "行驶证编号不能为空")
    private String drivingLicenseNo;
    @NotBlank(message = "行驶证OSS对象键不能为空")
    private String drivingLicenseObjectKey;
    @NotBlank(message = "车辆备案资料OSS对象键不能为空")
    private String registrationArchiveObjectKey;

    @NotNull(message = "购置税实缴金额不能为空")
    @Min(value = 0, message = "购置税实缴金额不能小于0")
    private Long purchaseTaxCents;

    @NotNull(message = "上牌服务费实收金额不能为空")
    @Min(value = 0, message = "上牌服务费实收金额不能小于0")
    private Long licenseFeeCents;
}
