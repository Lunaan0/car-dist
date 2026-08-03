package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 学习分类展示信息及当前车主的汇总进度。 */
@Data
public class LearningCategoryVO {

    private Long id;
    private String categoryCode;
    private String categoryName;
    private String summary;
    private String footerTip;
    private String coverObjectKey;
    private String coverUrl;
    private Integer sortOrder;
    private String status;
    private Long contentCount;
    private Long completedCount;
    private Integer progressPercent;
    private Long continueContentId;
    private String continueContentTitle;
}

