package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 单个还款期次的人工提醒发送结果。 */
@Data
public class RepaymentNotificationLogVO {
    private Long id;
    private String sceneCode;
    private String sceneName;
    private String outId;
    private String appPushTitle;
    private String appPushContent;
    private Boolean appPushSuccess;
    private Boolean smsAttempted;
    private Boolean smsSuccess;
    private String smsMessage;
    private String dispatchStatus;
    private LocalDateTime createTime;
}
