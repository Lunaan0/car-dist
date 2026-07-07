package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistMessageNotifySceneDTO {

    @NotBlank(message = "通知场景编码不能为空")
    private String sceneCode;

    private String sceneName;

    @NotBlank(message = "业务分类编码不能为空")
    private String businessTypeCode;

    private String businessTypeName;

    private String sceneDescription;

    @NotBlank(message = "通知场景触发时机编码不能为空")
    private String triggerTimingCode;

    private String triggerTimingName;

    private String receiverScope;

    @NotNull(message = "通知场景总开关不能为空")
    private Boolean sceneEnabled;

    @NotNull(message = "通知场景的APP推送开关不能为空")
    private Boolean appPushEnabled;

    private String appPushTitleTemplate;

    private String appPushContentTemplate;

    private String appPushRedirectPath;

    @NotNull(message = "通知场景的短信推送开关不能为空")
    private Boolean smsEnabled;

    private String smsSignName;

    private String smsTemplateCode;

    private String smsContentExample;

    @NotNull(message = "通知场景的微信消息开关不能为空")
    private Boolean wechatEnabled;

    private String wechatTemplateId;

    private String wechatPagePath;

    private String wechatContentExample;

    private Integer sortOrder;

    private String remark;
}
