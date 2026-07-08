package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class DistOpsWarningPageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String warningType;

    private String severity;

    private String warningStatus;

    private String keyword;
}
