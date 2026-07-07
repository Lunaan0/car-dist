package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class DistEquitySummaryVO {

    private Long totalGrantCount;

    private Long totalRecipientCount;

    private BigDecimal totalEquityAmount;

    private BigDecimal totalOptionAmount;

    private BigDecimal totalShareQuantity;

    private Long pendingCount;

    private Long lockedCount;

    private Long activeCount;

    private String officialNotice;
}
