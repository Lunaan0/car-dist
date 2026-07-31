package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 财务台账管理视图，不下发计算快照和后台更新审计字段。 */
@Data
public class FinanceLedgerVO {

    private Long id;
    private String ledgerNo;
    private String ledgerType;
    private String businessType;
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private Long storeId;
    private Long amountCents;
    private String ledgerStatus;
    private Long settlementId;
    private Long withdrawalId;
    private LocalDateTime occurredTime;
    private LocalDateTime availableTime;
    private String reversalReason;
    private String reversedBy;
    private LocalDateTime reversedTime;
}
