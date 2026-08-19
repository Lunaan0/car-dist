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
        + "OR (dispatch_status = 'processing' AND update_time < DATE_SUB(NOW(), INTERVAL 5 MINUTE)))")
    int reclaimDispatchLog(@Param("sceneCode") String sceneCode,
                           @Param("receiverUserId") Long receiverUserId,
                           @Param("outId") String outId);

    /**
     * 在调用外部短信供应商前持久化“已经尝试”状态。该标记只允许从未尝试变为已尝试，
     * 进程即使在供应商返回成功后、最终结果落库前崩溃，Outbox 重放也不会再次发送同一短信。
     */
    @Update("UPDATE dist_message_notify_log SET sms_attempted = 1, sms_success = NULL, "
        + "sms_template_code = #{templateCode}, sms_message = '短信发送处理中', update_time = NOW() "
        + "WHERE id = #{id} AND (sms_attempted IS NULL OR sms_attempted = 0 OR sms_success = 0)")
    int markSmsAttemptStarted(@Param("id") Long id, @Param("templateCode") String templateCode);
}
