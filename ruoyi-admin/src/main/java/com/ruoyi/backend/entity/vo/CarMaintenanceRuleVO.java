package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 车型厂家保养规则原始数据。 */
@Data
public class CarMaintenanceRuleVO {
    private Long id;
    private Long modelId;
    private String modelName;
    private Long variantId;
    private String variantName;
    private Integer firstMaintenanceMileageKm;
    private Integer regularIntervalKm;
    private Integer ruleVersion;
    private Boolean enabled;
    private String remark;
    private LocalDateTime updateTime;
}
