package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.Map;

@Data
public class DistMessageNotifyDispatchDTO {

    @NotBlank(message = "通知场景编码不能为空")
    private String sceneCode;

    private Long receiverUserId;

    private String phoneNumber;

    private String openid;

    private String smsTemplateCode;

    private String wechatTemplateId;

    private String wechatPage;

    private String outId;

    private Map<String, String> smsTemplateParams;

    private Map<String, String> wechatData;
}
