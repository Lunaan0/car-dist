package com.ruoyi.extend.service.impl;

import com.aliyun.dypnsapi20170525.Client;
import com.aliyun.dypnsapi20170525.models.GetMobileRequest;
import com.aliyun.dypnsapi20170525.models.GetMobileResponse;
import com.aliyun.teaopenapi.models.Config;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.AliyunPhoneAuthProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunPhoneAuthService {

    private static final String SUCCESS_CODE = "OK";

    private final AliyunPhoneAuthProperties properties;

    public boolean isEnabled() {
        return Boolean.TRUE.equals(properties.getEnabled());
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public String getMobileByToken(String accessToken) {
        if (StringUtils.isEmpty(accessToken)) {
            throw new ServiceException("号码认证accessToken不能为空");
        }
        String trimmedAccessToken = accessToken.trim();
        String mockMobile = resolveMockMobile(trimmedAccessToken);
        if (StringUtils.isNotEmpty(mockMobile)) {
            return mockMobile;
        }

        validateReady();
        try {
            GetMobileRequest request = new GetMobileRequest();
            request.setAccessToken(trimmedAccessToken);
            GetMobileResponse response = buildClient().getMobile(request);
            if (response == null || response.getBody() == null || !SUCCESS_CODE.equals(response.getBody().getCode())) {
                String message = response != null && response.getBody() != null ? response.getBody().getMessage() : "未知错误";
                throw new ServiceException("阿里云号码认证取号失败: " + message);
            }
            if (response.getBody().getGetMobileResultDTO() == null
                || StringUtils.isEmpty(response.getBody().getGetMobileResultDTO().getMobile())) {
                throw new ServiceException("阿里云号码认证未返回有效手机号");
            }
            return response.getBody().getGetMobileResultDTO().getMobile().trim();
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("阿里云号码认证取号异常", e);
            throw new ServiceException("阿里云号码认证调用异常");
        }
    }

    private String resolveMockMobile(String accessToken) {
        if (!Boolean.TRUE.equals(properties.getMockEnabled())) {
            return null;
        }
        String prefix = StringUtils.isEmpty(properties.getMockTokenPrefix()) ? "mock:" : properties.getMockTokenPrefix().trim();
        if (!accessToken.startsWith(prefix)) {
            return null;
        }
        String mobile = accessToken.substring(prefix.length()).trim();
        if (StringUtils.isEmpty(mobile)) {
            throw new ServiceException("号码认证测试token未包含手机号");
        }
        return mobile;
    }

    private void validateReady() {
        if (!isEnabled()) {
            throw new ServiceException("阿里云号码认证未开启，请先检查 aliyun.phone-auth.enabled 配置");
        }
        if (!isConfigured()) {
            throw new ServiceException("阿里云号码认证配置不完整，请先补全 AccessKey 和 Endpoint 配置");
        }
    }

    private Client buildClient() throws Exception {
        Config config = new Config();
        config.setAccessKeyId(properties.getAccessKeyId());
        config.setAccessKeySecret(properties.getAccessKeySecret());
        config.setEndpoint(properties.getEndpoint());
        return new Client(config);
    }
}
