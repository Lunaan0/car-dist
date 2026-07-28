package com.ruoyi.extend.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 在应用启动期阻止真实微信订阅消息以缺失或错误配置运行，避免业务触发后才暴露凭据问题。
 */
@Component
@RequiredArgsConstructor
public class WeChatSubscribeConfigurationValidator {

    private final WeChatProperties weChatProperties;

    @PostConstruct
    public void validate() {
        weChatProperties.validateSubscribeConfiguration();
    }
}
