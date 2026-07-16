package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FinanceMaterialVO {
    private Long id;
    private String materialType;
    private String fileName;
    private String objectKey;
    private String reviewStatus;
    private String reviewRemark;
    private String reviewedBy;
    private LocalDateTime reviewedTime;
}
