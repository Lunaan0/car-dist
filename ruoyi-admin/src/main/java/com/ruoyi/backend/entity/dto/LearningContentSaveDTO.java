package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/** 后台新增或编辑学习内容的参数。 */
@Data
public class LearningContentSaveDTO {

    private Long id;

    @NotBlank(message = "分类编码不能为空")
    private String categoryCode;

    @NotBlank(message = "标题不能为空")
    @Size(max = 100, message = "标题不能超过100个字符")
    private String title;

    @NotBlank(message = "摘要不能为空")
    @Size(max = 500, message = "摘要不能超过500个字符")
    private String summary;

    @Size(max = 32, message = "标签不能超过32个字符")
    private String tag;

    @NotNull(message = "预计学习时长不能为空")
    @Min(value = 1, message = "预计学习时长不能小于1分钟")
    @Max(value = 999, message = "预计学习时长不能大于999分钟")
    private Integer estimatedMinutes;

    @NotBlank(message = "内容类型不能为空")
    private String contentType;

    private String contentHtml;

    @Size(max = 500, message = "封面对象键不能超过500个字符")
    private String coverObjectKey;

    @Size(max = 128, message = "媒体桶名称不能超过128个字符")
    private String mediaBucket;

    @Size(max = 500, message = "媒体对象键不能超过500个字符")
    private String mediaObjectKey;

    private String mediaAccessPolicy;

    @NotNull(message = "排序不能为空")
    @Min(value = 0, message = "排序不能小于0")
    @Max(value = 9999, message = "排序不能大于9999")
    private Integer sortOrder;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveStartTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveEndTime;

    @Size(max = 64, message = "政策编码不能超过64个字符")
    private String policyCode;

    @Size(max = 32, message = "版本号不能超过32个字符")
    private String versionNo;
}

