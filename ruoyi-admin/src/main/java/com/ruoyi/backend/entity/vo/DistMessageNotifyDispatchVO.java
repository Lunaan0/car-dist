package com.ruoyi.backend.entity.vo;

import lombok.Data;

@Data
public class DistMessageNotifyDispatchVO {

    private String sceneCode;

    private String sceneName;

    private Boolean appPushAttempted;

    private Boolean appPushSuccess;

    private String appPushMessage;

    private String appPushTitle;

    private String appPushContent;

    private Boolean smsAttempted;

    private Boolean smsSuccess;

    private String smsMessage;

    private String smsTemplateCode;

    private String smsCode;

    private String smsBizId;

    private Boolean wechatAttempted;

    private Boolean wechatSuccess;

    private String wechatMessage;

    private String wechatTemplateId;
}
