package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_message_notify_scene")
public class DistMessageNotifyScene extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long configId;

    private String sceneCode;

    private String sceneName;

    private String businessTypeCode;

    private String businessTypeName;

    private String sceneDescription;

    private String triggerTimingCode;

    private String triggerTimingName;

    private String receiverScope;

    private Integer sceneEnabled;

    private Integer appPushEnabled;

    private String appPushTitleTemplate;

    private String appPushContentTemplate;

    private String appPushRedirectPath;

    private Integer smsEnabled;

    private String smsSignName;

    private String smsTemplateCode;

    private String smsContentExample;

    private Integer wechatEnabled;

    private String wechatTemplateId;

    private String wechatPagePath;

    private String wechatContentExample;

    private Integer sortOrder;
}
