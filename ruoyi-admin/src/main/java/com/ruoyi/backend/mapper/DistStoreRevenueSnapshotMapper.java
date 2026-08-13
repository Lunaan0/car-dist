package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistStoreRevenueSnapshot;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DistStoreRevenueSnapshotMapper extends BaseMapper<DistStoreRevenueSnapshot> {

    /**
     * 通过数据库原子增量维护累计快照。支付事务已用业务订单状态 CAS 保证每次确认只会进入一次，
     * 此处不先读后写，避免不同订单并发支付时覆盖彼此的累计金额。
     */
    @Insert("""
        INSERT INTO dist_store_revenue_snapshot (store_id, total_revenue_cents, snapshot_time)
        VALUES (#{storeId}, #{deltaCents}, #{snapshotTime})
        ON DUPLICATE KEY UPDATE
            total_revenue_cents = total_revenue_cents + VALUES(total_revenue_cents),
            snapshot_time = VALUES(snapshot_time)
        """)
    int adjustRevenue(@Param("storeId") Long storeId,
                      @Param("deltaCents") long deltaCents,
                      @Param("snapshotTime") java.time.LocalDateTime snapshotTime);
}
