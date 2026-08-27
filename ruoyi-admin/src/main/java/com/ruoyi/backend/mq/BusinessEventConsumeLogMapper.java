package com.ruoyi.backend.mq;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface BusinessEventConsumeLogMapper extends BaseMapper<BusinessEventConsumeLog> {

    /** 复合唯一键查询，供死信页显示当前人工重试请求状态。 */
    @Select("SELECT id, event_id, consumer_name, aggregate_type, aggregate_id, aggregate_sequence, retry_status, "
        + "retry_count, next_retry_time, last_error, claim_token, claim_until, requested_by, requested_time, "
        + "published_time, create_time, update_time "
        + "FROM business_event_retry_request WHERE event_id = #{eventId} AND consumer_name = #{consumerName} LIMIT 1")
    BusinessEventRetryRequest selectRetryRequest(@Param("eventId") String eventId,
                                                  @Param("consumerName") String consumerName);
}
