package com.ruoyi.server.entity.vo;

import lombok.Data;

@Data
public class CarVariantAdminVo {

    private Long id;

    private Long modelId;

    private String name;

    private String imagePath;

    private String originalImagePath;

    private Long priceCents;

    /** 仅后台返回的车型默认直接成本，金额单位为分；用户端车型 VO 不复用这些字段。 */
    private Long vehicleCostCents;
    private Long licenseCostCents;
    private Long gpsCostCents;
    private Long customerServiceCostCents;
    private Long insuranceCostCents;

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
