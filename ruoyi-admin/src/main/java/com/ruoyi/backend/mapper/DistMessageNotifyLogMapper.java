package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistMessageNotifyLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Select;

public interface DistMessageNotifyLogMapper extends BaseMapper<DistMessageNotifyLog> {

    /** 查询指定业务提醒在频控窗口内是否已经生成，依赖 scene/receiver/out_id 前缀索引。 */
    @Select("SELECT COUNT(1) FROM dist_message_notify_log WHERE scene_code = #{sceneCode} "
        + "AND receiver_user_id = #{receiverUserId} AND out_id LIKE CONCAT(#{outIdPrefix}, '%') "
        + "AND create_time >= DATE_SUB(NOW(), INTERVAL 5 MINUTE)")
    int countRecentByOutIdPrefix(@Param("sceneCode") String sceneCode,
                                 @Param("receiverUserId") Long receiverUserId,
                                 @Param("outIdPrefix") String outIdPrefix);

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
     * 先以独立事务落库渠道租约，再调用外部供应商。仅 pending、明确 failed 可以再次认领；
     * sending 超时表示进程可能在供应商受理后中断，必须先转为 unknown，不能自动重发。
     */
    @Update("UPDATE dist_message_notify_log SET sms_status = 'sending', sms_claim_token = #{claimToken}, "
        + "sms_claim_until = DATE_ADD(NOW(), INTERVAL 5 MINUTE), sms_sending_time = NOW(), sms_attempted = 1, "
        + "sms_success = NULL, sms_template_code = #{templateCode}, sms_message = '短信发送处理中', "
        + "sms_last_error = NULL, update_time = NOW() WHERE id = #{id} AND "
        + "(sms_status IS NULL OR sms_status IN ('pending', 'failed'))")
    int claimSmsChannel(@Param("id") Long id, @Param("claimToken") String claimToken,
                        @Param("templateCode") String templateCode);

    /** 发送租约到期不是可安全重试的失败，供应商是否已经受理未知，必须转人工核对。 */
    @Update("UPDATE dist_message_notify_log SET sms_status = 'unknown', sms_success = NULL, "
        + "sms_claim_token = NULL, sms_claim_until = NULL, sms_last_error = '短信发送租约已过期，供应商受理结果未知', "
        + "sms_message = '短信发送结果待人工核对', update_time = NOW() WHERE id = #{id} "
        + "AND sms_status = 'sending' AND (sms_claim_until IS NULL OR sms_claim_until <= NOW())")
    int expireSmsSendingChannel(@Param("id") Long id);

    @Update("UPDATE dist_message_notify_log SET sms_status = #{status}, sms_success = "
        + "CASE WHEN #{status} = 'succeeded' THEN 1 WHEN #{status} = 'failed' THEN 0 ELSE NULL END, "
        + "sms_code = #{code}, sms_biz_id = #{bizId}, sms_message = #{message}, sms_last_error = "
        + "CASE WHEN #{status} = 'succeeded' THEN NULL ELSE #{message} END, sms_claim_token = NULL, "
        + "sms_claim_until = NULL, update_time = NOW() WHERE id = #{id} AND sms_status = 'sending' "
        + "AND sms_claim_token = #{claimToken}")
    int completeSmsChannel(@Param("id") Long id, @Param("claimToken") String claimToken,
                           @Param("status") String status, @Param("code") String code,
                           @Param("bizId") String bizId, @Param("message") String message);

    @Update("UPDATE dist_message_notify_log SET wechat_status = 'sending', wechat_claim_token = #{claimToken}, "
        + "wechat_claim_until = DATE_ADD(NOW(), INTERVAL 5 MINUTE), wechat_sending_time = NOW(), wechat_attempted = 1, "
        + "wechat_success = NULL, wechat_template_id = #{templateId}, wechat_message = '微信订阅消息发送处理中', "
        + "wechat_last_error = NULL, update_time = NOW() WHERE id = #{id} AND "
        + "(wechat_status IS NULL OR wechat_status IN ('pending', 'failed'))")
    int claimWechatChannel(@Param("id") Long id, @Param("claimToken") String claimToken,
                           @Param("templateId") String templateId);

    /** 微信发送请求的超时同样不能推断为失败，禁止自动重发一次性订阅消息。 */
    @Update("UPDATE dist_message_notify_log SET wechat_status = 'unknown', wechat_success = NULL, "
        + "wechat_claim_token = NULL, wechat_claim_until = NULL, wechat_last_error = '微信发送租约已过期，供应商受理结果未知', "
        + "wechat_message = '微信发送结果待人工核对', update_time = NOW() WHERE id = #{id} "
        + "AND wechat_status = 'sending' AND (wechat_claim_until IS NULL OR wechat_claim_until <= NOW())")
    int expireWechatSendingChannel(@Param("id") Long id);

    @Update("UPDATE dist_message_notify_log SET wechat_status = #{status}, wechat_success = "
        + "CASE WHEN #{status} = 'succeeded' THEN 1 WHEN #{status} = 'failed' THEN 0 ELSE NULL END, "
        + "wechat_message = #{message}, wechat_last_error = CASE WHEN #{status} = 'succeeded' THEN NULL ELSE #{message} END, "
        + "wechat_claim_token = NULL, wechat_claim_until = NULL, update_time = NOW() WHERE id = #{id} "
        + "AND wechat_status = 'sending' AND wechat_claim_token = #{claimToken}")
    int completeWechatChannel(@Param("id") Long id, @Param("claimToken") String claimToken,
                              @Param("status") String status, @Param("message") String message);
}
