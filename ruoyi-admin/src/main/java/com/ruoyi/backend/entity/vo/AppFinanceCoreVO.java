package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 门店端财务中心核心数据。
 *
 * <p>对应财务中心页面顶部的四个指标卡片：门店总收益（累计）、本月佣金（本月累计）、
 * 待结算金额、已结算金额。金额统一使用分返回，客户端负责格式化展示。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppFinanceCoreVO {

    /** 门店总收益（分），支付成功后累加、退款后回冲的门店订单实收快照累计金额。 */
    private Long totalIncomeCents;

    /** 本月佣金（分），本自然月内入账的佣金类型台账累计金额 */
    private Long monthlyCommissionCents;

    /** 待结算金额（分），状态为 pending 或 settling 的台账累计金额 */
    private Long pendingSettlementCents;

    /** 已结算金额（分），状态为 settled、withdrawing 或 withdrawn 的台账累计金额 */
    private Long settledCents;

    /** 待生效预估佣金（分），尚未生成财务台账的订单收益归属。 */
    private Long pendingActivationCents;
}
