package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class CarModelAdminQueryDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String keyword;

    private String brand;

    private Integer statusCode;

    private String categoryName;

    private Boolean isActive;
}
