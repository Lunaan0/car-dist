package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 保险产品上架状态更新参数。
 * 启用产品才会出现在 App 的保险方案选择列表中；停用只影响后续选择，历史保单保持不变。
 */
@Data
public class InsuranceProductStatusUpdateDTO {

    @NotBlank(message = "产品状态不能为空")
    @Pattern(regexp = "enabled|disabled", message = "产品状态只能为enabled或disabled")
    private String status;
}
