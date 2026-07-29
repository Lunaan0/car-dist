package com.ruoyi.backend.entity.vo;

import lombok.Data;

/**
 * 保险工作台原始统计数据。
 *
 * <p>金额全部以分返回，由前端统一格式化为元；已收业绩只统计有效且已确认收款的保单，
 * 避免把草稿、撤单或尚未到账的预计佣金计入已实现业绩。</p>
 */
@Data
public class InsuranceDashboardVO {

    /** 全部可见保单数量。 */
    private long policyCount;

    /** 待确认收款的有效保单数量。 */
    private long pendingPaymentCount;

    /** 未来 7 天内到期的有效保单数量。 */
    private long expiringWithin7DaysCount;

    /** 未来 60 天内到期的有效保单数量。 */
    private long expiringWithin60DaysCount;

    /** 当前可见范围内的出险理赔事件数量。 */
    private long claimCount;

    /** 已收保费，单位：分。 */
    private long paidPremiumCents;

    /** 已收保单产生的佣金，单位：分。 */
    private long paidCommissionCents;
}
