package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** 保险方案管理视图。 */
@Data
public class InsuranceProductVO {
    private Long id;
    private String insurerName;
    private String productName;
    private String insuranceType;
    private String coverageContent;
    private String coverageConfigJson;
    private String deductibleClause;
    private Long suggestedPremiumCents;
    private Long defaultCostCents;
    private String status;
    private List<Long> coverageItemIds;
    private List<String> coverageItemNames;
}
