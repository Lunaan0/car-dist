package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

/**
 * 门店每日实收快照，用于收益趋势展示。
 *
 * <p>以支付确认日期归集订单实收金额和订单笔数。退款会回冲原支付日期，确保图表与累计实收快照口径一致。</p>
 */
@Data
@TableName("dist_store_revenue_daily_snapshot")
public class DistStoreRevenueDailySnapshot {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long storeId;

    private LocalDate revenueDate;

    /** 当日门店订单实收金额，单位为分。 */
    private Long revenueCents;

    /** 当日实收订单笔数。退款回冲时相应减少。 */
    private Integer orderCount;
}
