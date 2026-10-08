package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.util.Date;

@Data
public class CarModelAdminVo {

    private Long id;

    private String code;

    private String name;

    private String imagePath;

    private String originalImagePath;

    private String brand;

    private String category;

    private String description;

    private Integer status;

    private Boolean isActive;

    private Integer sortOrder;

    private String remark;

    private String createBy;

    private Date createTime;

    private String updateBy;

    private Date updateTime;

    private Integer variantCount;

    private Long minPriceCents;

    private Long maxPriceCents;

    private Long defaultVariantId;

    private String defaultVariantName;

    private Long defaultPriceCents;
}
