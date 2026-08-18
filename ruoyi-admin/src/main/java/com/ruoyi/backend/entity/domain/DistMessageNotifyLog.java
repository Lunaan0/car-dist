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

    private Boolean wechatAttempted;

    private Boolean wechatSuccess;

    private String wechatTemplateId;

    private String wechatPage;

    private String wechatMessage;

    private String wechatDataJson;

    private String dispatchStatus;
}
