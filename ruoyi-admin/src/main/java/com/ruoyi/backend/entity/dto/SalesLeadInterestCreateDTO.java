package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 客户选择门店后提交的购车意向。 */
@Data
public class SalesLeadInterestCreateDTO {
    @NotNull(message = "意向门店不能为空")
    private Long storeId;
    private Long desiredCarModelId;
    @Size(max = 128, message = "意向车型名称不能超过128个字符")
    private String desiredCarModelName;
}
