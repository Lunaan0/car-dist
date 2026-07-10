package com.ruoyi.extend.service.impl;

import com.aliyun.dypnsapi20170525.Client;
import com.aliyun.dypnsapi20170525.models.CheckSmsVerifyCodeRequest;
import com.aliyun.dypnsapi20170525.models.CheckSmsVerifyCodeResponse;
import com.aliyun.dypnsapi20170525.models.CheckSmsVerifyCodeResponseBody;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeRequest;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeResponse;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeResponseBody;
import com.aliyun.teaopenapi.models.Config;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.AliyunSmsAuthProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunSmsAuthService {

    private static final String SUCCESS_CODE = "OK";
    private static final String VERIFY_RESULT_PASS = "PASS";
    private static final String CLOUD_GENERATED_CODE_PLACEHOLDER = "##code##";

    private final AliyunSmsAuthProperties properties;
    private final ObjectMapper objectMapper;

    public void sendVerifyCode(String sceneCode,
                               String phoneNumber,
                               int validTimeSeconds,
                               int intervalSeconds,
                               int codeLength,
                               String codeTemplateParamName) {
        String normalizedPhone = normalizePhone(phoneNumber);
        validateReady(sceneCode);

        try {
            SendSmsVerifyCodeRequest request = new SendSmsVerifyCodeRequest();
            request.setPhoneNumber(normalizedPhone);
            request.setCountryCode(properties.resolveCountryCode());
            request.setSignName(properties.getSignName().trim());
            request.setTemplateCode(properties.resolveTemplateCode(sceneCode));
            request.setTemplateParam(buildTemplateParam(validTimeSeconds, codeTemplateParamName));
            request.setCodeType(safeCodeType());
            request.setCodeLength((long) codeLength);
            request.setValidTime((long) validTimeSeconds);
            request.setInterval((long) intervalSeconds);
            request.setDuplicatePolicy(safeDuplicatePolicy());
            request.setReturnVerifyCode(Boolean.TRUE.equals(properties.getReturnVerifyCode()));
            request.setOutId(buildOutId(sceneCode));

            String schemeName = properties.resolveSchemeName(sceneCode);
            if (StringUtils.isNotEmpty(schemeName)) {
                request.setSchemeName(schemeName);
            }

            SendSmsVerifyCodeResponse response = buildClient().sendSmsVerifyCode(request);
            SendSmsVerifyCodeResponseBody body = response == null ? null : response.getBody();
            if (body == null || !Boolean.TRUE.equals(body.getSuccess()) || !SUCCESS_CODE.equals(body.getCode())) {
                String message = body == null ? "未知错误" : body.getMessage();
                throw new ServiceException("阿里云短信认证验证码发送失败: " + message);
            }
            String bizId = body.getModel() == null ? null : body.getModel().getBizId();
            log.info("阿里云短信认证验证码发送成功, scene={}, phone={}, bizId={}", sceneCode, normalizedPhone, bizId);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("阿里云短信认证验证码发送异常, scene={}, phone={}", sceneCode, normalizedPhone, e);
            throw new ServiceException("阿里云短信认证验证码发送异常");
        }
    }

    public boolean checkVerifyCode(String sceneCode, String phoneNumber, String verifyCode) {
        String normalizedPhone = normalizePhone(phoneNumber);
        if (StringUtils.isEmpty(verifyCode)) {
            throw new ServiceException("短信验证码不能为空");
        }
        validateReady(sceneCode);

        try {
            CheckSmsVerifyCodeRequest request = new CheckSmsVerifyCodeRequest();
            request.setPhoneNumber(normalizedPhone);
            request.setCountryCode(properties.resolveCountryCode());
            request.setVerifyCode(verifyCode.trim());
            request.setCaseAuthPolicy(1L);

            String schemeName = properties.resolveSchemeName(sceneCode);
            if (StringUtils.isNotEmpty(schemeName)) {
                request.setSchemeName(schemeName);
            }

            CheckSmsVerifyCodeResponse response = buildClient().checkSmsVerifyCode(request);
            CheckSmsVerifyCodeResponseBody body = response == null ? null : response.getBody();
            if (body == null || !Boolean.TRUE.equals(body.getSuccess()) || !SUCCESS_CODE.equals(body.getCode())) {
                String message = body == null ? "未知错误" : body.getMessage();
                throw new ServiceException("阿里云短信认证验证码核验失败: " + message);
            }
            String verifyResult = body.getModel() == null ? null : body.getModel().getVerifyResult();
            return VERIFY_RESULT_PASS.equals(verifyResult);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("阿里云短信认证验证码核验异常, scene={}, phone={}", sceneCode, normalizedPhone, e);
            throw new ServiceException("阿里云短信认证验证码核验异常");
        }
    }

    private String buildTemplateParam(int validTimeSeconds, String codeTemplateParamName) {
        Map<String, String> templateParams = new LinkedHashMap<>();
        // 必须使用 ##code## 占位符让阿里云短信认证服务生成验证码；
        // 如果后端自行生成具体验证码再传入，阿里云 CheckSmsVerifyCode 将无法完成云端核验。
        templateParams.put(resolveCodeTemplateParamName(codeTemplateParamName), CLOUD_GENERATED_CODE_PLACEHOLDER);
        templateParams.put("min", String.valueOf(Math.max(1, (int) Math.ceil(validTimeSeconds / 60.0D))));
        try {
            return objectMapper.writeValueAsString(templateParams);
        } catch (JsonProcessingException e) {
            throw new ServiceException("短信认证模板参数序列化失败");
        }
    }

    private String resolveCodeTemplateParamName(String codeTemplateParamName) {
        return StringUtils.isEmpty(codeTemplateParamName) ? "code" : codeTemplateParamName.trim();
    }

    private String buildOutId(String sceneCode) {
        String normalizedSceneCode = StringUtils.isEmpty(sceneCode) ? "app" : sceneCode.trim();
        return normalizedSceneCode + ":" + System.currentTimeMillis();
    }

    private String normalizePhone(String phoneNumber) {
        if (StringUtils.isEmpty(phoneNumber)) {
            throw new ServiceException("短信认证手机号不能为空");
        }
        return phoneNumber.trim();
    }

    private void validateReady(String sceneCode) {
        if (!Boolean.TRUE.equals(properties.getEnabled())) {
            throw new ServiceException("阿里云短信认证服务未启用，请先检查 aliyun.sms-auth.enabled 配置");
        }
        if (!properties.isBaseConfigured()) {
            throw new ServiceException("阿里云短信认证服务配置不完整，缺少: "
                + String.join("、", properties.missingBaseConfigNames()));
        }
        if (!properties.isConfigured(sceneCode)) {
            throw new ServiceException("阿里云短信认证服务未配置当前场景模板编码，缺少: "
                + String.join("、", properties.missingSceneConfigNames(sceneCode)));
        }
    }

    private Long safeCodeType() {
        return properties.getCodeType() == null ? 1L : properties.getCodeType();
    }

    private Long safeDuplicatePolicy() {
        return properties.getDuplicatePolicy() == null ? 1L : properties.getDuplicatePolicy();
    }

    private Client buildClient() throws Exception {
        Config config = new Config();
        config.setAccessKeyId(properties.getAccessKeyId());
        config.setAccessKeySecret(properties.getAccessKeySecret());
        config.setEndpoint(properties.getEndpoint());
        return new Client(config);
    }
}
