package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 结算单逐笔核税当前值。金额单位均为分，台账金额为创建/首次复核时的快照。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_finance_settlement_tax_item")
public class DistFinanceSettlementTaxItem extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long settlementId;
    private Long ledgerId;
    private Long grossAmountCents;
    private Long suggestedTaxCents;
    private Long taxAmountCents;
    private Long netAmountCents;
    private String adjustmentReason;
    private String adjustedBy;
    private LocalDateTime adjustedTime;
}
