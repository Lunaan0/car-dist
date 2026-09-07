package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

@Data
public class DividendBatchItemVO {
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
    private Long ledgerId;
    private String itemStatus;
    /** 仅财务后台批次详情返回；区域代理月度汇总 VO 永远不包含订单字段。 */
    private List<IncomeAllocationVO> allocations;
}
