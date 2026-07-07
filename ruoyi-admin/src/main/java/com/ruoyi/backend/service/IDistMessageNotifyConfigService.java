package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifyTestSmsDTO;
import com.ruoyi.extend.model.AliyunSmsSendResult;

import java.util.Map;

public interface IDistMessageNotifyConfigService {

    DistMessageNotifyConfigDTO getConfig();

    DistMessageNotifyConfigDTO getRuntimeConfig();

    void saveConfig(DistMessageNotifyConfigDTO dto);

    AliyunSmsSendResult sendTestSms(DistMessageNotifyTestSmsDTO dto);

    AliyunSmsSendResult sendSceneSms(String sceneCode, String phoneNumber, Map<String, String> templateParams, String outId);
}
