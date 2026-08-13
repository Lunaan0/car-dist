package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;

/** 门店每日订单实收原始快照。金额格式和图表坐标由客户端处理。 */
@Data
public class StoreRevenueTrendVO {

    private LocalDate revenueDate;

    /** 当日实收金额，单位为分。 */
    private Long revenueCents;

    /** 当日实收订单笔数。 */
    private Integer orderCount;
}
