package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** App 与管理端共用的销售套餐原始数据。 */
@Data
public class CarSalePackageVo {
    private Long id;
    private Long variantId;
    private String packageName;
    private String description;
    private List<String> packageContent;
    private Long priceAdjustmentCents;
    private Boolean isActive;
    private Integer sortOrder;
    private String remark;
}
