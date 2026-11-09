package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.util.Date;
import java.util.List;

@Data
public class CarModelAdminVo {

    private Long id;

    private String code;

    private String name;

    private String imagePath;

    private String originalImagePath;

    /** 详情图对象键列表（由 detail_images 逗号分隔字段拆分），用于编辑表单回填。 */
    private List<String> detailImages;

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
