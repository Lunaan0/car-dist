package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 业务员本人佣金收益汇总。
 *
 * <p>该对象只汇总已经存在的财务台账，不会根据当前分佣规则重新计算金额，也不会触发
 * 台账同步、结算或提现。所有金额均为分，客户端负责按自己的展示规则转换为元。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "业务员佣金收益汇总")
public class SalesmanCommissionIncomeSummaryVO {

    @Schema(description = "冻结金额，状态为 pending，单位分")
    private Long pendingAmountCents;

    @Schema(description = "可提现金额，即 settled 且尚未绑定提现单的金额，单位分")
    private Long availableAmountCents;

    @Schema(description = "已结算金额，包含 settled、withdrawing 和 withdrawn 状态，单位分")
    private Long settledAmountCents;

    @Schema(description = "已满足业务条件、待财务处理金额，包含 available 和 settling，单位分")
    private Long pendingFinanceAmountCents;

    @Schema(description = "提现中金额，单位分")
    private Long withdrawingAmountCents;

    @Schema(description = "已提现金额，单位分")
    private Long withdrawnAmountCents;

    @Schema(description = "按收益类型汇总的原始金额")
    private List<IncomeTypeSummaryVO> incomeTypes;

    @Schema(description = "常规佣金按台账快照 roleLevel 汇总的原始金额；没有层级快照的记录不在该列表中")
    private List<LevelSummaryVO> regularCommissionLevels;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "收益类型汇总")
    public static class IncomeTypeSummaryVO {
        @Schema(description = "台账类型：commission 或 delivery_service_fee")
        private String ledgerType;

        @Schema(description = "未冲正台账总金额，单位分")
        private Long totalAmountCents;

        @Schema(description = "待结算金额，单位分")
        private Long pendingAmountCents;

        @Schema(description = "可提现金额，单位分")
        private Long availableAmountCents;

        @Schema(description = "已结算金额，单位分")
        private Long settledAmountCents;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "常规佣金层级汇总")
    public static class LevelSummaryVO {
        @Schema(description = "分佣层级，取台账快照 roleLevel")
        private Integer roleLevel;

        @Schema(description = "未冲正常规佣金总额，单位分")
        private Long amountCents;
    }
}
