package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/** 运维预警管理视图。 */
@Data
public class DistOpsWarningVO {
    private Long id;
    private String warningCode;
    private String warningType;
    private String warningName;
    private String severity;
    private String warningStatus;
    private String businessType;
    private Long businessId;
    private String businessNo;
    private Long relatedOrderId;
    private Long subjectUserId;
    private String subjectName;
    private String subjectPhone;
    private Long storeId;
    private String storeName;
    private String regionText;
    private String warningTitle;
    private String warningContent;
    private String metricValue;
    private Integer overdueDays;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime firstDetectedTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastDetectedTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime resolvedTime;
}
