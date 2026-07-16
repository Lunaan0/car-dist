package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FinanceMaterialReviewDTO {
    @NotNull(message = "资料不能为空")
    private Long materialId;
    @NotBlank(message = "核验结果不能为空")
    private String reviewStatus;
    @Size(max = 500, message = "核验说明不能超过500个字符")
    private String reviewRemark;
}
