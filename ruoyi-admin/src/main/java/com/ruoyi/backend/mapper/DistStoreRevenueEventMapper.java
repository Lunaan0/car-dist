package com.ruoyi.backend.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/** 记录门店实收快照已经应用过的不可变支付事件，避免 Outbox 重试重复累计。 */
@Mapper
public interface DistStoreRevenueEventMapper {

    /**
     * 只有首次插入事件时才允许继续更新累计/日快照；重复事件返回 0。
     * 事件表与快照更新必须处于同一事务，后续更新失败时 claim 会一并回滚。
     */
    @Insert("""
        INSERT IGNORE INTO dist_store_revenue_event
            (event_id, event_type, biz_type, biz_id, amount_cents, occurred_at, create_time)
        VALUES (#{eventId}, #{eventType}, #{bizType}, #{bizId}, #{amountCents}, #{occurredAt}, NOW())
        """)
    int claim(@Param("eventId") String eventId,
              @Param("eventType") String eventType,
              @Param("bizType") String bizType,
              @Param("bizId") Long bizId,
              @Param("amountCents") long amountCents,
              @Param("occurredAt") LocalDateTime occurredAt);
}
