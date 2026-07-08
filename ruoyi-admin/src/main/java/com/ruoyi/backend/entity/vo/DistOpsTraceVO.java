package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DistOpsTraceVO {

    private String traceType;

    private String traceTypeName;

    private String traceId;

    private String businessNo;

    private String title;

    private String content;

    private String operatorName;

    private String subjectName;

    private String status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime occurredTime;
}
