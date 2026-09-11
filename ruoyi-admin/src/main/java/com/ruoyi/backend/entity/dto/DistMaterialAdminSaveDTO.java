package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Data
public class DistMaterialAdminSaveDTO {

    private Long id;

    @NotBlank(message = "素材标题不能为空")
    private String title;

    private String subTitle;

    @NotBlank(message = "素材类型不能为空")
    private String materialType;

    private String categoryName;

    private String topicName;

    private String featureTags;

    /**
     * 适用车型/车系；留空表示全车型通用，保存服务会将空白值归一化为 null。
     */
    private String applicableModel;

    private String coverUrl;

    private String contentUrl;

    private String contentText;

    private String shareTitle;

    private String shareDesc;

    private String shareText;

    private String pricePolicy;

    @NotBlank(message = "合规提示不能为空")
    private String complianceNotice;

    private Integer posterWidth;

    private Integer posterHeight;

    private Integer videoDuration;

    private Long fileSize;

    private Integer allowPreview;

    private Integer allowSave;

    private Integer allowShare;

    private String status;

    @Min(value = 0, message = "排序值不能小于0")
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
