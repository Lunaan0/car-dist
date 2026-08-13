package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 门店累计实收快照。
 *
 * <p>该快照只记录顾客已支付并归属于门店的订单实收金额，不包含佣金、结算或提现等平台内部资金流。
 * 因而它可作为“门店总收益”的稳定数据源，避免把本月佣金误展示为累计订单收入。</p>
 */
@Data
@TableName("dist_store_revenue_snapshot")
public class DistStoreRevenueSnapshot {

    @TableId(value = "store_id", type = IdType.INPUT)
    private Long storeId;

    /** 历史所有有效门店订单的实收累计金额，单位为分。 */
    private Long totalRevenueCents;

    /** 最近一次支付或退款同步到快照的时间。 */
    private LocalDateTime snapshotTime;
}
