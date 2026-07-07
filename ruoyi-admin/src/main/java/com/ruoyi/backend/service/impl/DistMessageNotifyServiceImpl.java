package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifySceneDTO;
import com.ruoyi.backend.entity.vo.DistMessageNotifyDispatchVO;
import com.ruoyi.backend.service.IDistMessageNotifyConfigService;
import com.ruoyi.backend.service.IDistMessageNotifyService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.WeChatProperties;
import com.ruoyi.extend.model.AliyunSmsSendResult;
import com.ruoyi.extend.service.AliyunSmsService;
import com.ruoyi.extend.service.impl.WeChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DistMessageNotifyServiceImpl implements IDistMessageNotifyService {

    private final IDistMessageNotifyConfigService distMessageNotifyConfigService;
    private final IDistUserService distUserService;
    private final IDistUserReminderSettingService distUserReminderSettingService;
    private final AliyunSmsService aliyunSmsService;
    private final WeChatService weChatService;
    private final WeChatProperties weChatProperties;

    @Override
    public DistMessageNotifyDispatchVO dispatchSceneNotification(DistMessageNotifyDispatchDTO dto) {
        if (dto == null) {
            throw new ServiceException("通知分发参数不能为空");
        }
        DistMessageNotifyConfigDTO config = distMessageNotifyConfigService.getRuntimeConfig();
        DistMessageNotifySceneDTO sceneConfig = resolveSceneConfig(config, dto.getSceneCode());
        DistUser receiver = dto.getReceiverUserId() == null ? null : distUserService.getById(dto.getReceiverUserId());
        DistMessageNotifyDispatchVO result = new DistMessageNotifyDispatchVO();
        result.setSceneCode(sceneConfig.getSceneCode());
        result.setSceneName(sceneConfig.getSceneName());
        applyAppPushResult(result, config, sceneConfig);
        applySmsResult(result, config, sceneConfig, dto, receiver);
        applyWechatResult(result, config, sceneConfig, dto, receiver);
        return result;
    }

    private void applyAppPushResult(DistMessageNotifyDispatchVO result, DistMessageNotifyConfigDTO config, DistMessageNotifySceneDTO sceneConfig) {
        result.setAppPushTitle(sceneConfig.getAppPushTitleTemplate());
        result.setAppPushContent(sceneConfig.getAppPushContentTemplate());
        if (!Boolean.TRUE.equals(config.getConfigEnabled()) || !Boolean.TRUE.equals(sceneConfig.getSceneEnabled())
            || !Boolean.TRUE.equals(config.getAppPushEnabled()) || !Boolean.TRUE.equals(sceneConfig.getAppPushEnabled())) {
            result.setAppPushAttempted(false);
            result.setAppPushSuccess(false);
            result.setAppPushMessage("APP推送通道未开启");
            return;
        }
        result.setAppPushAttempted(false);
        result.setAppPushSuccess(false);
        result.setAppPushMessage("APP推送通道已预留，当前版本暂未接入具体推送供应商");
    }

    private void applySmsResult(DistMessageNotifyDispatchVO result, DistMessageNotifyConfigDTO config, DistMessageNotifySceneDTO sceneConfig,
                                DistMessageNotifyDispatchDTO dto, DistUser receiver) {
        String templateCode = StringUtils.isNotEmpty(dto.getSmsTemplateCode()) ? dto.getSmsTemplateCode() : sceneConfig.getSmsTemplateCode();
        result.setSmsTemplateCode(templateCode);
        if (!Boolean.TRUE.equals(config.getConfigEnabled()) || !Boolean.TRUE.equals(sceneConfig.getSceneEnabled())
            || !Boolean.TRUE.equals(config.getSmsEnabled()) || !Boolean.TRUE.equals(sceneConfig.getSmsEnabled())) {
            result.setSmsAttempted(false);
            result.setSmsSuccess(false);
            result.setSmsMessage("短信通道未开启");
            return;
        }
        String phoneNumber = StringUtils.isNotEmpty(dto.getPhoneNumber()) ? dto.getPhoneNumber() : (receiver == null ? null : receiver.getPhone());
        if (StringUtils.isEmpty(phoneNumber)) {
            result.setSmsAttempted(false);
            result.setSmsSuccess(false);
            result.setSmsMessage("缺少短信接收手机号");
            return;
        }
        try {
            AliyunSmsSendResult sendResult;
            if (StringUtils.isNotEmpty(templateCode)) {
                sendResult = aliyunSmsService.sendSms(phoneNumber, templateCode, dto.getSmsTemplateParams(), dto.getOutId());
            } else {
                sendResult = aliyunSmsService.sendSceneSms(sceneConfig.getSceneCode(), phoneNumber, dto.getSmsTemplateParams(), dto.getOutId());
            }
            result.setSmsAttempted(true);
            result.setSmsSuccess(Boolean.TRUE.equals(sendResult.getSuccess()));
            result.setSmsMessage(sendResult.getMessage());
            result.setSmsCode(sendResult.getCode());
            result.setSmsBizId(sendResult.getBizId());
        } catch (Exception e) {
            result.setSmsAttempted(true);
            result.setSmsSuccess(false);
            result.setSmsMessage(e.getMessage());
        }
    }

    private void applyWechatResult(DistMessageNotifyDispatchVO result, DistMessageNotifyConfigDTO config, DistMessageNotifySceneDTO sceneConfig,
                                   DistMessageNotifyDispatchDTO dto, DistUser receiver) {
        String templateId = StringUtils.isNotEmpty(dto.getWechatTemplateId())
            ? dto.getWechatTemplateId()
            : StringUtils.isNotEmpty(sceneConfig.getWechatTemplateId()) ? sceneConfig.getWechatTemplateId() : weChatProperties.getTemplateId(sceneConfig.getSceneCode());
        String page = StringUtils.isNotEmpty(dto.getWechatPage())
            ? dto.getWechatPage()
            : StringUtils.isNotEmpty(sceneConfig.getWechatPagePath()) ? sceneConfig.getWechatPagePath() : weChatProperties.getPagePath(sceneConfig.getSceneCode());
        result.setWechatTemplateId(templateId);
        if (!Boolean.TRUE.equals(config.getConfigEnabled()) || !Boolean.TRUE.equals(sceneConfig.getSceneEnabled())
            || !Boolean.TRUE.equals(config.getWechatEnabled()) || !Boolean.TRUE.equals(sceneConfig.getWechatEnabled())) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("微信消息通道未开启");
            return;
        }
        String openid = StringUtils.isNotEmpty(dto.getOpenid()) ? dto.getOpenid() : (receiver == null ? null : receiver.getOpenid());
        if (StringUtils.isEmpty(openid)) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("接收用户未绑定微信openid");
            return;
        }
        if (StringUtils.isEmpty(templateId)) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("当前场景未配置微信订阅模板ID");
            return;
        }
        if (!canUserReceiveWechatTemplate(receiver, templateId)) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("用户未授权当前微信订阅模板或未开启微信订阅提醒");
            return;
        }
        Map<String, String> data = dto.getWechatData() == null ? Collections.emptyMap() : dto.getWechatData();
        try {
            boolean success = weChatService.sendSubscribeMessage(openid, templateId, page, data);
            result.setWechatAttempted(true);
            result.setWechatSuccess(success);
            result.setWechatMessage(success ? "微信订阅消息发送成功" : "微信订阅消息发送失败");
        } catch (Exception e) {
            log.error("微信消息发送异常, sceneCode={}, openid={}", sceneConfig.getSceneCode(), openid, e);
            result.setWechatAttempted(true);
            result.setWechatSuccess(false);
            result.setWechatMessage(e.getMessage());
        }
    }

    private DistMessageNotifySceneDTO resolveSceneConfig(DistMessageNotifyConfigDTO config, String sceneCode) {
        if (StringUtils.isEmpty(sceneCode)) {
            throw new ServiceException("通知场景编码不能为空");
        }
        return config.getSceneConfigs().stream()
            .filter(item -> sceneCode.equals(item.getSceneCode()))
            .findFirst()
            .orElseThrow(() -> new ServiceException("未找到通知场景配置: " + sceneCode));
    }

    private boolean canUserReceiveWechatTemplate(DistUser receiver, String templateId) {
        if (receiver == null || receiver.getId() == null) {
            return true;
        }
        DistUserReminderSetting setting = distUserReminderSettingService.getOne(Wrappers.<DistUserReminderSetting>lambdaQuery()
            .eq(DistUserReminderSetting::getUserId, receiver.getId())
            .last("limit 1"));
        if (setting == null || !Integer.valueOf(1).equals(setting.getWxSubscribeEnabled())) {
            return false;
        }
        List<String> templateIds = splitTemplateIds(setting.getWxTemplateIds());
        return templateIds.isEmpty() || templateIds.contains(templateId);
    }

    private List<String> splitTemplateIds(String templateIds) {
        if (StringUtils.isEmpty(templateIds)) {
            return Collections.emptyList();
        }
        return Arrays.stream(templateIds.split(","))
            .map(String::trim)
            .filter(StringUtils::isNotEmpty)
            .toList();
    }
}
