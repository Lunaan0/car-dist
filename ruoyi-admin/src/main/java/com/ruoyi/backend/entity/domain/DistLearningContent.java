package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 车主学习中心的一节图文、视频或 PDF 内容。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_learning_content")
public class DistLearningContent extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long categoryId;
    private String title;
    private String summary;
    private String tag;
    private Integer estimatedMinutes;
    private String contentType;
    private String contentHtml;
    private String coverObjectKey;
    private String mediaBucket;
    private String mediaObjectKey;
    private String mediaAccessPolicy;
    private Integer sortOrder;
    private String publishStatus;
    private LocalDateTime publishTime;
    private LocalDateTime effectiveStartTime;
    private LocalDateTime effectiveEndTime;
    private String policyCode;
    private String versionNo;
    private Long previousContentId;

    @TableLogic(value = "0", delval = "2")
    private String delFlag;
}

