package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FinanceLedgerQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String ledgerType;
    /** 常规佣金页的来源分类：direct_referral 或 hierarchy。 */
    private String commissionCategory;
    private String ledgerStatus;
    /** 支持按台账编号模糊查询。 */
    private String ledgerNo;
    private Long beneficiaryUserId;
    private LocalDateTime beginTime;
    private LocalDateTime endTime;
}
