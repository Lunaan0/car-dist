package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 保险保障项目管理视图。 */
@Data
public class InsuranceCoverageItemVO {
    private Long id;
    private String itemCode;
    private String itemName;
    private String insuranceType;
    private String itemCategory;
    private String coverageDescription;
    private Long defaultPremiumCents;
    private Integer sortOrder;
    private String status;
}
