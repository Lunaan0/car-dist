package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Date;

/** 学习内容列表、详情和后台管理共用的读取对象。 */
@Data
public class LearningContentVO {

    private Long id;
    private Long categoryId;
    private String categoryCode;
    private String categoryName;
    private String title;
    private String summary;
    private String tag;
    private Integer estimatedMinutes;
    private String contentType;
    private String contentHtml;
    private String coverObjectKey;
    private String coverUrl;
    private String mediaBucket;
    private String mediaObjectKey;
    private String mediaAccessPolicy;
    private String mediaUrl;
    private Integer sortOrder;
    private String publishStatus;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveStartTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveEndTime;

    private String policyCode;
    private String versionNo;
    private Long previousContentId;
    private Integer progressPercent;
    private BigDecimal lastPosition;
    private String learningStatus;
    private Long previousId;
    private Long nextId;
    private Long learningUserCount;
    private Long completedCount;
    private Integer completionRate;
    private String createBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
    private String updateBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
    private String remark;
}

