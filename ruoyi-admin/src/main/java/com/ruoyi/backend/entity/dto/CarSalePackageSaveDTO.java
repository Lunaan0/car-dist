package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 车源后台销售套餐保存参数。 */
@Data
public class CarSalePackageSaveDTO {
    private Long id;
    @NotNull(message = "所属车型版本不能为空")
    private Long variantId;
    @NotBlank(message = "套餐名称不能为空")
    @Size(max = 64, message = "套餐名称不能超过64个字符")
    private String packageName;
    @Size(max = 500, message = "套餐说明不能超过500个字符")
    private String description;
    /** JSON 字符串数组。 */
    private String packageContent;
    @NotNull(message = "套餐金额调整不能为空")
    private Long priceAdjustmentCents;
    private Boolean isActive;
    @Min(value = 0, message = "排序不能小于0")
    @Max(value = 32767, message = "排序不能超过32767")
    private Integer sortOrder;
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;
}
