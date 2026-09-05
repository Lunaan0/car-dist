package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class IncomeAllocationQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private Long orderId;
    private Long beneficiaryUserId;
    private String roleLevel;
    private String benefitType;
    private String allocationStatus;
    private String settlementMode;
    private String sourceType;
    private String batchState;
    private java.time.LocalDateTime beginTime;
    private java.time.LocalDateTime endTime;
}
