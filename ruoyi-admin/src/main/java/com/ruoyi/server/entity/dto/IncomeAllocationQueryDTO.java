package com.ruoyi.server.entity.dto;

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
    /** 查询空值或当前逐单来源字典未识别的历史来源。 */
    private Boolean unclassifiedSource;
    private String batchState;
    private java.time.LocalDateTime beginTime;
    private java.time.LocalDateTime endTime;
}
