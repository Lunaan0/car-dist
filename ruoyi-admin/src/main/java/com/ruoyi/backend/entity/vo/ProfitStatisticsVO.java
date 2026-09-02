package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 利润统计汇总，金额均为分；缺失成本的利润项不计入净利润。 */
@Data
public class ProfitStatisticsVO {
    private Long itemCount;
    private Long confirmedItemCount;
    private Long draftItemCount;
    private Long incompleteItemCount;
    private Long revenueCents;
    private Long directCostCents;
    private Long businessTaxCents;
    private Long commissionExpenseCents;
    private Long passThroughCents;
    private Long grossProfitCents;
    private Long netProfitCents;
    private Long confirmedNetProfitCents;
    private String caliberRemark;
}
