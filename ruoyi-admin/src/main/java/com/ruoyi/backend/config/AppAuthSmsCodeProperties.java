package com.ruoyi.backend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.auth.sms-code")
public class AppAuthSmsCodeProperties {

    private Boolean enabled = true;

    private Integer ttlSeconds = 300;

    private Integer resendIntervalSeconds = 60;

    private Integer codeLength = 6;

    private String templateParamName = "code";

    private Boolean testModeEnabled = false;

    private String testCode = "123456";
}
