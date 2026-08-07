package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 业务员配件订单页顶部统计，金额统一以分为单位返回。 */
@Data
public class SalesmanAccessoryOrderStatisticsVO {

    /** 今日创建且已对当前业务员产生分佣的去重订单数。 */
    private Long todayOrderCount;

    /** 今日发生的配件订单佣金，单位：分。 */
    private Long todayCommissionCents;

    /** 本月发生的配件订单佣金，单位：分。 */
    private Long monthCommissionCents;
}
