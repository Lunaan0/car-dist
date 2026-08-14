package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistMessageNotifyLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface DistMessageNotifyLogMapper extends BaseMapper<DistMessageNotifyLog> {

    @Insert("INSERT IGNORE INTO dist_message_notify_log "
        + "(scene_code, scene_name, receiver_user_id, out_id, dispatch_status, create_by, update_by, create_time, update_time) "
        + "VALUES (#{sceneCode}, #{sceneName}, #{receiverUserId}, #{outId}, 'processing', 'system', 'system', NOW(), NOW())")
    int claimDispatchLog(@Param("sceneCode") String sceneCode,
                          @Param("sceneName") String sceneName,
                          @Param("receiverUserId") Long receiverUserId,
                          @Param("outId") String outId);

    @Update("UPDATE dist_message_notify_log SET dispatch_status = 'processing', update_time = NOW() "
        + "WHERE scene_code = #{sceneCode} AND receiver_user_id = #{receiverUserId} AND out_id = #{outId} "
        + "AND (dispatch_status IN ('failed', 'partial_success', 'skipped') "
        + "OR (dispatch_status = 'processing' AND update_time < DATE_SUB(NOW(), INTERVAL 10 MINUTE)))")
    int reclaimDispatchLog(@Param("sceneCode") String sceneCode,
                           @Param("receiverUserId") Long receiverUserId,
                           @Param("outId") String outId);
}
