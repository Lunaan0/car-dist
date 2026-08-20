package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 牌证部审核临牌资料；驳回时必须填写原因。 */
@Data
public class CarOrderLicenseTempPlateReviewDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    @NotBlank(message = "审核结果不能为空")
    private String reviewStatus;
    private String reviewRemark;
}
