package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_message_notify_log")
public class DistMessageNotifyLog extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String sceneCode;

    private String sceneName;

    private Long receiverUserId;

    private String receiverName;

    private String receiverPhone;

    private String receiverOpenid;

    private String outId;

    private String businessTargetType;
    private Long businessOrderId;
    private Long appointmentChangeId;
    private String receiverRole;

    private Boolean appPushAttempted;

    private Boolean appPushSuccess;

    private String appPushTitle;

    private String appPushContent;

    private String appPushMessage;

    private Boolean smsAttempted;

    private Boolean smsSuccess;

    private String smsTemplateCode;

    private String smsCode;

    private String smsBizId;

    private String smsMessage;

    private String smsParamsJson;

    /** pending/sending/succeeded/failed/unknown；unknown 不能自动重发。 */
    private String smsStatus;
    private String smsClaimToken;
    private java.time.LocalDateTime smsClaimUntil;
    private java.time.LocalDateTime smsSendingTime;
    private String smsLastError;

    private Boolean wechatAttempted;

    private Boolean wechatSuccess;

    private String wechatTemplateId;

    private String wechatPage;

    private String wechatMessage;

    private String wechatDataJson;

    /** 微信订阅消息独立于短信维护发送租约，避免一个渠道覆盖另一个渠道的结果。 */
    private String wechatStatus;
    private String wechatClaimToken;
    private java.time.LocalDateTime wechatClaimUntil;
    private java.time.LocalDateTime wechatSendingTime;
    private String wechatLastError;

    private String dispatchStatus;
}
