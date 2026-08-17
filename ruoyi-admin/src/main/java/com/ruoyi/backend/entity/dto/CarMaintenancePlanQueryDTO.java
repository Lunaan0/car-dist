package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 后台车辆保养计划分页条件。 */
@Data
public class CarMaintenancePlanQueryDTO {
    @Min(1)
    private Integer pageNum = 1;
    @Min(1)
    @Max(100)
    private Integer pageSize = 10;
    private String keyword;
    private Long modelId;
    private Long variantId;
    private String planStatus;
}
