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

    /**
     * 素材是否允许预览，0 不允许、1 允许。
     * 该值直接对应素材管理端配置，客户端据此决定是否展示预览操作。
     */
    private Integer allowPreview;

    /**
     * 素材是否允许保存，0 不允许、1 允许。
     */
    private Integer allowSave;

    /**
     * 素材是否允许分享，0 不允许、1 允许。
     */
    private Integer allowShare;
}
