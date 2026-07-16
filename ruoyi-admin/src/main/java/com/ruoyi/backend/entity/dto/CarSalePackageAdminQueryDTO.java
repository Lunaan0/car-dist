package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 车辆套餐管理分页查询条件。 */
@Data
public class CarSalePackageAdminQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
    private Long modelId;
    private Long variantId;
    private String packageName;
    private Boolean isActive;
}
