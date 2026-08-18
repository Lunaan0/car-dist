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

    /** 原始业务跳转目标，由服务端通知编排写入，客户端不得指定。 */
    private String businessTargetType;
    private Long businessOrderId;
    private Long appointmentChangeId;
    private String receiverRole;

    /**
     * App 站内通知使用的模板变量。短信、微信各自存在渠道模板，不能复用其参数
     * 作为站内文案的唯一来源，否则站内通知会保留 {orderNo} 这类未渲染占位符。
     */
    private Map<String, String> appPushTemplateParams;

    private Map<String, String> smsTemplateParams;

    private Map<String, String> wechatData;
}
