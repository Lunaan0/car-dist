package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 单份上牌资料审核请求。 */
@Data
public class CarOrderLicenseMaterialReviewDTO {
    @NotNull(message = "资料ID不能为空")
    private Long materialId;
    @NotBlank(message = "审核结果不能为空")
    private String reviewStatus;
    @Size(max = 500, message = "审核说明不能超过500个字符")
    private String reviewRemark;
}
