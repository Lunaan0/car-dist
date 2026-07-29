package com.ruoyi.backend.entity.vo;

import lombok.Data;

@Data
public class CarVariantAdminVo {

    private Long id;

    private Long modelId;

    private String name;

    private Long priceCents;

    private Integer rangeKm;

    private Integer driveType;

    private Integer energyType;

    private Integer seats;

    private String features;

    private String specificationsJson;

    private Boolean isDefault;

    private Integer warrantyYears;

    private String warrantyScope;

    private String remark;
}
