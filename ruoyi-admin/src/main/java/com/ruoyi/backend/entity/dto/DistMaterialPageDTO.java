package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class DistMaterialPageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String title;

    private String keyword;

    private String materialType;

    private String categoryName;

    private String topicName;

    private String applicableModel;

    private String auditStatus;

    private String status;
}
