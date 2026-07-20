package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FinanceLedgerQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String ledgerType;
    private String ledgerStatus;
    private Long beneficiaryUserId;
    private LocalDateTime beginTime;
    private LocalDateTime endTime;
}
