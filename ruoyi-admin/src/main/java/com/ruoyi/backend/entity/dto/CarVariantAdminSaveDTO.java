package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class CarVariantAdminSaveDTO {

    private Long id;

    private Long modelId;

    private String name;

    private Long priceCents;

    private Integer rangeKm;

    private Integer driveType;

    private Integer energyType;

    private Integer seats;

    private String features;

    private Boolean isDefault;
}
