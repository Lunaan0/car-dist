package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 档案附件公开元数据；绝不向客户端暴露 OSS bucket 或 objectKey。 */
@Data
public class VehicleArchiveFileVO {
    private String sourceKey;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private String reviewStatus;
    /** 附件审核状态中文展示文案；reviewStatus 保留原始编码供业务判断。 */
    private String reviewStatusName;
    private LocalDateTime createdTime;
    private boolean customerVisible;
    private boolean previewable;
    private boolean downloadable;
}
