package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 车辆套餐表单使用的车型版本下拉项。 */
@Data
public class CarSalePackageVariantOptionVo {
    private Long modelId;
    private Long variantId;
    private String modelCode;
    private String modelName;
    private String variantName;
}
