package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 结算单逐笔扣税不可变审计记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_finance_settlement_tax_item_audit")
public class DistFinanceSettlementTaxItemAudit extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long settlementId;
    private Long ledgerId;
    private Long previousTaxAmountCents;
    private Long adjustedTaxAmountCents;
    private String adjustmentReason;
    private String adjustedBy;
    private LocalDateTime adjustedTime;
}
