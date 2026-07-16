package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** 车辆套餐独立管理页数据。 */
@Data
public class CarSalePackageAdminVo {
    private Long id;
    private Long modelId;
    private String modelCode;
    private String modelName;
    private Long variantId;
    private String variantName;
    private String packageName;
    private String description;
    /** Database JSON value used only while mapping the management list. */
    private String packageContentJson;
    private List<String> packageContent;
    private Long priceAdjustmentCents;
    private Boolean isActive;
    private Integer sortOrder;
    private String remark;
}
