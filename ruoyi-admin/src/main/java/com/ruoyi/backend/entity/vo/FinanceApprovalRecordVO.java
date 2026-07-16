package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FinanceApprovalRecordVO {
    private Long id;
    private String fromStatus;
    private String toStatus;
    private String actionRemark;
    private String operatorName;
    private LocalDateTime createTime;
}
