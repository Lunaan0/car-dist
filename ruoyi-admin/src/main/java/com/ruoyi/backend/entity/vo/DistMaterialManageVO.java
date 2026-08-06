package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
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

    /**
     * 管理端日期选择器和保存接口统一使用空格分隔的日期时间格式。
     * 返回值必须与 {@code DistMaterialAdminSaveDTO} 的接收格式一致，避免编辑已有素材且不修改时间时，
     * 将接口返回的 ISO 时间（含 T）原样提交而触发反序列化异常。
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishStartTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishEndTime;
    private String publishedBy;
    private LocalDateTime publishedTime;
    private String offlineBy;
    private LocalDateTime offlineTime;
    private String offlineReason;
    private String remark;
    private Date createTime;
}
