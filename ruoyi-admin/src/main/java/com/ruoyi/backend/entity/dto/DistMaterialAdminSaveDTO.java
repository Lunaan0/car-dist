package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DistMaterialAdminSaveDTO {

    private Long id;

    private String title;

    private String subTitle;

    private String materialType;

    private String categoryName;

    private String topicName;

    private String featureTags;

    private String applicableModel;

    private String coverUrl;

    private String contentUrl;

    private String contentText;

    private String shareTitle;

    private String shareDesc;

    private String shareText;

    private String pricePolicy;

    private String complianceNotice;

    private Integer posterWidth;

    private Integer posterHeight;

    private Integer videoDuration;

    private Long fileSize;

    private Integer allowPreview;

    private Integer allowSave;

    private Integer allowShare;

    private Integer allowGenerate;

    private String status;

    private Integer sortOrder;

    private LocalDateTime publishStartTime;

    private LocalDateTime publishEndTime;

    private String remark;
}
