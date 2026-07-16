package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 车源后台实车库存分页查询条件。 */
@Data
public class CarVehicleAdminQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
    private Long modelId;
    private Long variantId;
    private Long storeId;
    private String vin;
    /** 库存状态原始编码，例如 available、unavailable。 */
    private String inventoryStatus;
}
