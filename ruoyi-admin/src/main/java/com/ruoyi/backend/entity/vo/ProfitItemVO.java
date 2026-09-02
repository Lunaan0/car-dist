package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

@Data
public class ProfitItemVO {
    private Long id;
    private Long carOrderId;
    private Long vehicleId;
    private String category;
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private Long revenueCents;
    private Long costCents;
    private Long businessTaxCents;
    private Long commissionExpenseCents;
    private Long passThroughCents;
    private Long profitCents;
    private Long netProfitCents;
    private Long marginBaseCents;
    private String entryMode;
    private String itemStatus;
    private LocalDateTime occurredTime;
    private String remark;
    private Date createTime;
}
