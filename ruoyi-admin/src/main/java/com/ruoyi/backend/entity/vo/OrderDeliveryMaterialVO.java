package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 前端展示交付资料所需的原始字段，不下发对象存储临时地址。 */
@Data
public class OrderDeliveryMaterialVO {
    private Long id;
    private String materialType;
    private String materialName;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private Integer sortOrder;
}
