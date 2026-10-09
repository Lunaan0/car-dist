package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.MoneyCallbackEvent;
import org.apache.ibatis.annotations.*;

@Mapper
public interface MoneyCallbackEventMapper extends BaseMapper<MoneyCallbackEvent> {
    @Insert("""
        INSERT INTO money_callback_event(event_key,payload_digest,provider,notification_kind,channel_profile_id,
          target_id,target_no,event_type,process_status,delivery_count,attempt_count,next_attempt_at,received_at,last_received_at)
        VALUES(#{eventKey},#{payloadDigest},#{provider},#{notificationKind},#{channelProfileId},
          #{targetId},#{targetNo},#{eventType},'PENDING',0,0,#{receivedAt},#{receivedAt},#{receivedAt})
        ON DUPLICATE KEY UPDATE id=id
        """)
    int insertIfAbsent(MoneyCallbackEvent event);
    @Select("SELECT * FROM money_callback_event WHERE event_key=#{key} FOR UPDATE")
    MoneyCallbackEvent lockByKey(@Param("key") String key);
    @Select("SELECT * FROM money_callback_event WHERE id=#{id} FOR UPDATE")
    MoneyCallbackEvent lockById(@Param("id") Long id);
}
