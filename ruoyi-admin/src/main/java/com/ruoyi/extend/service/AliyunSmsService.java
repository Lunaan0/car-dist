package com.ruoyi.extend.service;

import com.ruoyi.extend.model.AliyunSmsSendResult;

import java.util.Map;
import java.util.Set;

public interface AliyunSmsService {

    boolean isEnabled();

    boolean isConfigured();

    Set<String> getConfiguredSceneCodes();

    AliyunSmsSendResult sendSms(String phoneNumber, String templateCode, Map<String, String> templateParams, String outId);

    AliyunSmsSendResult sendSceneSms(String sceneCode, String phoneNumber, Map<String, String> templateParams, String outId);
}
