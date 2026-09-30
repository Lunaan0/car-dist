package com.ruoyi.extend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.AliyunSmsProperties;
import com.ruoyi.extend.model.AliyunSmsSendResult;
import com.ruoyi.extend.service.AliyunSmsService;
import com.aliyuncs.CommonRequest;
import com.aliyuncs.CommonResponse;
import com.aliyuncs.DefaultAcsClient;
import com.aliyuncs.IAcsClient;
import com.aliyuncs.exceptions.ClientException;
import com.aliyuncs.http.MethodType;
import com.aliyuncs.profile.DefaultProfile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunSmsServiceImpl implements AliyunSmsService {

    private static final String SMS_VERSION = "2017-05-25";
    private static final String SMS_ACTION = "SendSms";
    private static final String SUCCESS_CODE = "OK";

    private final AliyunSmsProperties aliyunSmsProperties;
    private final ObjectMapper objectMapper;

    @Override
    public boolean isEnabled() {
        return Boolean.TRUE.equals(aliyunSmsProperties.getEnabled());
    }

    @Override
    public boolean isConfigured() {
        return aliyunSmsProperties.isConfigured();
    }

    @Override
    public Set<String> getConfiguredSceneCodes() {
        return aliyunSmsProperties.getConfiguredSceneCodes();
    }

    @Override
    public String getSignName() {
        return aliyunSmsProperties.getSignName();
    }

    @Override
    public String getSceneTemplateCode(String sceneCode) {
        return aliyunSmsProperties.getTemplateCode(sceneCode);
    }

    @Override
    public AliyunSmsSendResult sendSms(String phoneNumber, String templateCode, Map<String, String> templateParams, String outId) {
        validateProviderReady();
        if (StringUtils.isEmpty(phoneNumber)) {
            throw new ServiceException("短信接收手机号不能为空");
        }
        if (StringUtils.isEmpty(templateCode)) {
            throw new ServiceException("短信模板编码不能为空");
        }
        try {
            CommonRequest request = new CommonRequest();
            request.setSysMethod(MethodType.POST);
            request.setSysDomain(aliyunSmsProperties.getDomain());
            request.setSysVersion(SMS_VERSION);
            request.setSysAction(SMS_ACTION);
            request.putQueryParameter("RegionId", aliyunSmsProperties.getRegionId());
            request.putQueryParameter("PhoneNumbers", phoneNumber.trim());
            request.putQueryParameter("SignName", aliyunSmsProperties.getSignName().trim());
            request.putQueryParameter("TemplateCode", templateCode.trim());
            if (StringUtils.isNotEmpty(outId)) {
                request.putQueryParameter("OutId", outId.trim());
            }
            if (templateParams != null && !templateParams.isEmpty()) {
                request.putQueryParameter("TemplateParam", objectMapper.writeValueAsString(templateParams));
            }

            CommonResponse response = buildClient().getCommonResponse(request);
            JsonNode body = objectMapper.readTree(response.getData());
            AliyunSmsSendResult result = new AliyunSmsSendResult();
            result.setPhoneNumber(phoneNumber.trim());
            result.setTemplateCode(templateCode.trim());
            result.setCode(body.path("Code").asText());
            result.setMessage(body.path("Message").asText());
            result.setRequestId(body.path("RequestId").asText());
            result.setBizId(body.path("BizId").asText());
            result.setSuccess(SUCCESS_CODE.equalsIgnoreCase(result.getCode()));
            if (!Boolean.TRUE.equals(result.getSuccess())) {
                log.error("阿里云短信发送失败, phone={}, templateCode={}, response={}", phoneNumber, templateCode, response.getData());
                throw new ServiceException("阿里云短信发送失败: " + result.getCode() + " - " + result.getMessage());
            }
            log.info("阿里云短信发送成功, phone={}, templateCode={}, bizId={}", phoneNumber, templateCode, result.getBizId());
            return result;
        } catch (ClientException e) {
            log.error("阿里云短信请求异常, phone={}, templateCode={}", phoneNumber, templateCode, e);
            throw new ServiceException("阿里云短信发送异常: " + e.getErrMsg());
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("阿里云短信发送异常, phone={}, templateCode={}", phoneNumber, templateCode, e);
            throw new ServiceException("阿里云短信发送异常");
        }
    }

    @Override
    public AliyunSmsSendResult sendSceneSms(String sceneCode, String phoneNumber, Map<String, String> templateParams, String outId) {
        if (StringUtils.isEmpty(sceneCode)) {
            throw new ServiceException("短信场景编码不能为空");
        }
        String templateCode = aliyunSmsProperties.getTemplateCode(sceneCode);
        if (StringUtils.isEmpty(templateCode)) {
            throw new ServiceException("场景[" + sceneCode + "]未在配置文件中设置短信模板编码");
        }
        AliyunSmsSendResult result = sendSms(phoneNumber, templateCode, templateParams, outId);
        result.setSceneCode(sceneCode.trim());
        return result;
    }

    private void validateProviderReady() {
        if (!isEnabled()) {
            throw new ServiceException("阿里云短信服务未启用，请先检查 aliyun.sms.enabled 配置");
        }
        if (!isConfigured()) {
            throw new ServiceException("阿里云短信配置不完整，请先补齐 accessKey、签名和区域配置");
        }
    }

    private IAcsClient buildClient() {
        DefaultProfile profile = DefaultProfile.getProfile(
            aliyunSmsProperties.getRegionId(),
            aliyunSmsProperties.getAccessKeyId(),
            aliyunSmsProperties.getAccessKeySecret()
        );
        return new DefaultAcsClient(profile);
    }
}
