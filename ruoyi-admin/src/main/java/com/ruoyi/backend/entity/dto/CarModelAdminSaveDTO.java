package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class CarModelAdminSaveDTO {

    private Long id;

    private String code;

    private String name;

    private String imagePath;

    private String brand;

    private String category;

    private String description;

    private Integer status;

    private Boolean isActive;

    private Integer sortOrder;

    private String remark;
}
