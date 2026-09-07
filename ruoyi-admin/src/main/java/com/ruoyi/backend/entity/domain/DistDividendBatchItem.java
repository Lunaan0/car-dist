package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 月度分红批次中一个代理层级受益人的汇总项。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_dividend_batch_item")
public class DistDividendBatchItem extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private String roleLevel;
    private Integer allocationCount;
    private Long grossAmountCents;
    private Long computedTaxCents;
    private Long taxAdjustmentCents;
    private Long finalTaxCents;
    private Long netAmountCents;
    private Long referenceAmountCents;
    private Long actualAmountCents;
    private String taxRuleSnapshotJson;
    private Long ledgerId;
    private String itemStatus;
}
