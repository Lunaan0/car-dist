package com.ruoyi.extend.service;

import com.ruoyi.extend.model.AliyunSmsSendResult;

import java.util.Map;
import java.util.Set;

public interface AliyunSmsService {

    boolean isEnabled();

    boolean isConfigured();

    Set<String> getConfiguredSceneCodes();

    /** 返回服务端统一维护的阿里云短信签名名称，不包含任何访问凭据。 */
    String getSignName();

    /** 返回服务端为指定场景配置的短信模板编码；未配置时返回 null。 */
    String getSceneTemplateCode(String sceneCode);

    AliyunSmsSendResult sendSms(String phoneNumber, String templateCode, Map<String, String> templateParams, String outId);

    AliyunSmsSendResult sendSceneSms(String sceneCode, String phoneNumber, Map<String, String> templateParams, String outId);
}
