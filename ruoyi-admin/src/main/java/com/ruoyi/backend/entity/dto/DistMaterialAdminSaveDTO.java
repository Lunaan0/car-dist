package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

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

    /**
     * 管理端日期选择器提交的格式为 yyyy-MM-dd HH:mm:ss。
     * 显式声明格式，避免 Jackson 按 LocalDateTime 默认 ISO 格式（含 T）反序列化失败。
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishStartTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishEndTime;

    private String remark;
}
