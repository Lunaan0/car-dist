package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class DistMessageNotifyConfigDTO {

    @NotNull(message = "消息通知配置总开关不能为空")
    private Boolean configEnabled;

    @NotNull(message = "APP推送总开关不能为空")
    private Boolean appPushEnabled;

    @NotNull(message = "短信推送总开关不能为空")
    private Boolean smsEnabled;

    @NotNull(message = "微信消息总开关不能为空")
    private Boolean wechatEnabled;

    @Valid
    @NotEmpty(message = "通知场景配置不能为空")
    @Size(min = 5, max = 5, message = "通知场景配置必须覆盖订单、售后、奖励、业绩、系统公告五类场景")
    private List<DistMessageNotifySceneDTO> sceneConfigs;

    private String configDescription;

    private String noticeBarText;

    private Boolean aliyunConfigured;

    private List<String> aliyunTemplateScenes;

    private Boolean wechatConfigured;

    private List<String> wechatTemplateScenes;
}
