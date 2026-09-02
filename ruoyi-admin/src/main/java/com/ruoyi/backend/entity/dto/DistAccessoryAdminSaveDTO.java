package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class DistAccessoryAdminSaveDTO {

    private Long id;

    private Integer categoryType;

    private String accessoryName;

    private String accessoryImage;

    private String applicableModel;

    private String specification;

    private String warrantyDesc;

    private BigDecimal price;

    private BigDecimal cost;

    private BigDecimal marketPrice;

    private Integer stock;

    private String unit;

    private String tags;

    private String status;

    private Integer sortOrder;

    private String remark;
}
