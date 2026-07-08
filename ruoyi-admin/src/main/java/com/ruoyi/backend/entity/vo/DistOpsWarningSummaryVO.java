package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DistOpsWarningSummaryVO {

    private Long totalActiveCount;

    private Long highSeverityCount;

    private Long resolvedCount;

    private Long stagnantOrderCount;

    private Long overdueRepaymentCount;

    private Long insuranceExpiredCount;

    private Long maintenanceDueCount;

    private Long benefitExpiredCount;

    private Long leadFollowUpOverdueCount;

    private Long operationTraceCount;

    private Long orderChangeTraceCount;

    private Long commissionTraceCount;

    private Long messageTraceCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastScanTime;
}
