package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistMessageNotifyLog;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifySceneDTO;
import com.ruoyi.backend.entity.vo.DistMessageNotifyDispatchVO;
import com.ruoyi.backend.mapper.DistMessageNotifyLogMapper;
import com.ruoyi.backend.service.IDistMessageNotifyConfigService;
import com.ruoyi.backend.service.IDistMessageNotifyService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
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
    private final DistMessageNotifyLogMapper distMessageNotifyLogMapper;
    private final ObjectMapper objectMapper;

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
        persistDispatchLog(dto, result, receiver);
        return result;
    }

    private void applyAppPushResult(DistMessageNotifyDispatchVO result, DistMessageNotifyConfigDTO config, DistMessageNotifySceneDTO sceneConfig) {
        result.setAppPushTitle(sceneConfig.getAppPushTitleTemplate());
        result.setAppPushContent(sceneConfig.getAppPushContentTemplate());
        if (!isChannelEnabled(config.getConfigEnabled(), sceneConfig.getSceneEnabled(),
            config.getAppPushEnabled(), sceneConfig.getAppPushEnabled())) {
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
        if (!isChannelEnabled(config.getConfigEnabled(), sceneConfig.getSceneEnabled(),
            config.getSmsEnabled(), sceneConfig.getSmsEnabled())) {
            result.setSmsAttempted(false);
            result.setSmsSuccess(false);
            result.setSmsMessage("短信通道未开启");
            return;
        }
        String phoneNumber = resolvePhoneNumber(dto, receiver);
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
        String templateId = resolveWechatTemplateId(dto, sceneConfig);
        String page = resolveWechatPage(dto, sceneConfig);
        result.setWechatTemplateId(templateId);
        if (!isChannelEnabled(config.getConfigEnabled(), sceneConfig.getSceneEnabled(),
            config.getWechatEnabled(), sceneConfig.getWechatEnabled())) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("微信消息通道未开启");
            return;
        }
        String openid = resolveOpenid(dto, receiver);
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

    private void persistDispatchLog(DistMessageNotifyDispatchDTO dto, DistMessageNotifyDispatchVO result, DistUser receiver) {
        try {
            DistMessageNotifyLog logEntity = new DistMessageNotifyLog();
            logEntity.setSceneCode(result.getSceneCode());
            logEntity.setSceneName(result.getSceneName());
            logEntity.setReceiverUserId(receiver == null ? dto.getReceiverUserId() : receiver.getId());
            logEntity.setReceiverName(receiver == null ? null : receiver.getRealName());
            logEntity.setReceiverPhone(resolvePhoneNumber(dto, receiver));
            logEntity.setReceiverOpenid(resolveOpenid(dto, receiver));
            logEntity.setOutId(dto.getOutId());
            logEntity.setAppPushAttempted(result.getAppPushAttempted());
            logEntity.setAppPushSuccess(result.getAppPushSuccess());
            logEntity.setAppPushTitle(result.getAppPushTitle());
            logEntity.setAppPushContent(result.getAppPushContent());
            logEntity.setAppPushMessage(result.getAppPushMessage());
            logEntity.setSmsAttempted(result.getSmsAttempted());
            logEntity.setSmsSuccess(result.getSmsSuccess());
            logEntity.setSmsTemplateCode(result.getSmsTemplateCode());
            logEntity.setSmsCode(result.getSmsCode());
            logEntity.setSmsBizId(result.getSmsBizId());
            logEntity.setSmsMessage(result.getSmsMessage());
            logEntity.setSmsParamsJson(writeJson(dto.getSmsTemplateParams()));
            logEntity.setWechatAttempted(result.getWechatAttempted());
            logEntity.setWechatSuccess(result.getWechatSuccess());
            logEntity.setWechatTemplateId(result.getWechatTemplateId());
            logEntity.setWechatPage(dto.getWechatPage());
            logEntity.setWechatMessage(result.getWechatMessage());
            logEntity.setWechatDataJson(writeJson(dto.getWechatData()));
            logEntity.setDispatchStatus(resolveDispatchStatus(result));
            logEntity.setCreateBy(SecurityUtils.getUsername());
            logEntity.setUpdateBy(SecurityUtils.getUsername());
            distMessageNotifyLogMapper.insert(logEntity);
        } catch (Exception ex) {
            log.error("保存消息推送留痕失败, sceneCode={}, outId={}", dto.getSceneCode(), dto.getOutId(), ex);
        }
    }

    private String resolveDispatchStatus(DistMessageNotifyDispatchVO result) {
        List<Boolean> attempts = Arrays.asList(result.getAppPushAttempted(), result.getSmsAttempted(), result.getWechatAttempted());
        boolean anyAttempted = attempts.stream().anyMatch(Boolean.TRUE::equals);
        if (!anyAttempted) {
            return "skipped";
        }
        List<Boolean> successes = Arrays.asList(result.getAppPushSuccess(), result.getSmsSuccess(), result.getWechatSuccess());
        long successCount = successes.stream().filter(Boolean.TRUE::equals).count();
        if (successCount == 0) {
            return "failed";
        }
        if (successCount == attempts.stream().filter(Boolean.TRUE::equals).count()) {
            return "success";
        }
        return "partial_success";
    }

    private boolean isChannelEnabled(Boolean configEnabled, Boolean sceneEnabled, Boolean globalChannelEnabled, Boolean sceneChannelEnabled) {
        return Boolean.TRUE.equals(configEnabled)
            && Boolean.TRUE.equals(sceneEnabled)
            && Boolean.TRUE.equals(globalChannelEnabled)
            && Boolean.TRUE.equals(sceneChannelEnabled);
    }

    private String resolvePhoneNumber(DistMessageNotifyDispatchDTO dto, DistUser receiver) {
        return StringUtils.isNotEmpty(dto.getPhoneNumber()) ? dto.getPhoneNumber() : (receiver == null ? null : receiver.getPhone());
    }

    private String resolveOpenid(DistMessageNotifyDispatchDTO dto, DistUser receiver) {
        return StringUtils.isNotEmpty(dto.getOpenid()) ? dto.getOpenid() : (receiver == null ? null : receiver.getOpenid());
    }

    private String resolveWechatTemplateId(DistMessageNotifyDispatchDTO dto, DistMessageNotifySceneDTO sceneConfig) {
        if (StringUtils.isNotEmpty(dto.getWechatTemplateId())) {
            return dto.getWechatTemplateId();
        }
        if (StringUtils.isNotEmpty(sceneConfig.getWechatTemplateId())) {
            return sceneConfig.getWechatTemplateId();
        }
        return weChatProperties.getTemplateId(sceneConfig.getSceneCode());
    }

    private String resolveWechatPage(DistMessageNotifyDispatchDTO dto, DistMessageNotifySceneDTO sceneConfig) {
        if (StringUtils.isNotEmpty(dto.getWechatPage())) {
            return dto.getWechatPage();
        }
        if (StringUtils.isNotEmpty(sceneConfig.getWechatPagePath())) {
            return sceneConfig.getWechatPagePath();
        }
        return weChatProperties.getPagePath(sceneConfig.getSceneCode());
    }

    private String writeJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return String.valueOf(value);
        }
    }
}
