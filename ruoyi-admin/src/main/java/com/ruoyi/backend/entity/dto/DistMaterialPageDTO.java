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

    /** 单个素材特质标签，用于业务员素材库的下拉筛选。 */
    private String featureTag;

    private String applicableModel;

    private String auditStatus;

    private String status;
}
