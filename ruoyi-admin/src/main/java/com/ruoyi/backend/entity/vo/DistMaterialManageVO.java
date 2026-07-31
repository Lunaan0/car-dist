package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.CommonPowerStatus;
import com.ruoyi.backend.enums.MaterialType;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

/** 后台营销素材管理视图，排除已经下线的兼容字段和写入审计字段。 */
@Data
public class DistMaterialManageVO {
    private Long id;
    private String title;
    private String subTitle;
    private MaterialType materialType;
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
    private CommonPowerStatus allowPreview;
    private CommonPowerStatus allowSave;
    private CommonPowerStatus allowShare;
    private String auditStatus;
    private String auditBy;
    private LocalDateTime auditTime;
    private String auditRemark;
    private String status;
    private Integer sortOrder;
    private LocalDateTime publishStartTime;
    private LocalDateTime publishEndTime;
    private String publishedBy;
    private LocalDateTime publishedTime;
    private String offlineBy;
    private LocalDateTime offlineTime;
    private String offlineReason;
    private String remark;
    private Date createTime;
}
