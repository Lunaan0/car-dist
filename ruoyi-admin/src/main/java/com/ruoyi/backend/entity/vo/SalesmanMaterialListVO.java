package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 业务员素材库卡片所需的原始素材字段。 */
@Data
public class SalesmanMaterialListVO {

    private Long id;
    private String title;
    private String materialType;
    private String topicName;
    private String featureTags;
    private String coverUrl;
}
