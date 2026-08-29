package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台驳回客户提交的正式双证。 */
@Data
public class CarOrderLicenseFormalDocRejectDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    @NotBlank(message = "正式资料类型不能为空")
    private String documentType;
    @NotBlank(message = "双证驳回原因不能为空")
    @Size(max = 500, message = "双证驳回原因不能超过500字")
    private String reviewRemark;
}
