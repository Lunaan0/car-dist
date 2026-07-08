package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class DistOpsTracePageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String traceType;

    private String keyword;

    private String beginTime;

    private String endTime;
}
