package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_ops_warning_record")
public class DistOpsWarningRecord extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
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
