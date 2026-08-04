package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 牌证部审核车主自主选号结果。 */
@Data
public class OwnerLicenseSelectionReviewDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;

    @NotBlank(message = "审核结果不能为空")
    private String reviewStatus;

    @Size(max = 500, message = "审核说明不能超过500个字符")
    private String reviewRemark;
}
