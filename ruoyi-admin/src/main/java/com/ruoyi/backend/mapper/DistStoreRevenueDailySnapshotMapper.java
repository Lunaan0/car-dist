package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistStoreRevenueDailySnapshot;
import com.ruoyi.backend.entity.vo.StoreRevenueTrendVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface DistStoreRevenueDailySnapshotMapper extends BaseMapper<DistStoreRevenueDailySnapshot> {

    /** 与累计快照同事务更新，确保趋势图可反映当天刚支付的订单。 */
    @Insert("""
        INSERT INTO dist_store_revenue_daily_snapshot (store_id, revenue_date, revenue_cents, order_count)
        VALUES (#{storeId}, #{revenueDate}, #{deltaCents}, #{orderCountDelta})
        ON DUPLICATE KEY UPDATE
            revenue_cents = revenue_cents + VALUES(revenue_cents),
            order_count = order_count + VALUES(order_count)
        """)
    int adjustDailyRevenue(@Param("storeId") Long storeId,
                           @Param("revenueDate") LocalDate revenueDate,
                           @Param("deltaCents") long deltaCents,
                           @Param("orderCountDelta") int orderCountDelta);

    @Select("""
        SELECT revenue_date AS revenueDate, revenue_cents AS revenueCents, order_count AS orderCount
        FROM dist_store_revenue_daily_snapshot
        WHERE store_id = #{storeId}
          AND revenue_date >= #{startDate}
          AND revenue_date <= #{endDate}
        ORDER BY revenue_date ASC
        """)
    List<StoreRevenueTrendVO> selectTrend(@Param("storeId") Long storeId,
                                          @Param("startDate") LocalDate startDate,
                                          @Param("endDate") LocalDate endDate);
}
