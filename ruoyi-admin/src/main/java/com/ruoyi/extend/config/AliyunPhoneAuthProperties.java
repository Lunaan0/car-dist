package com.ruoyi.extend.config;

import com.ruoyi.common.utils.StringUtils;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "aliyun.phone-auth")
public class AliyunPhoneAuthProperties {

    private Boolean enabled = false;

    private String endpoint = "dypnsapi.aliyuncs.com";

    private String accessKeyId = System.getenv("ALIYUN_ACCESS_KEY_ID");

    private String accessKeySecret = System.getenv("ALIYUN_ACCESS_KEY_SECRET");

    private Boolean mockEnabled = false;

    private String mockTokenPrefix = "mock:";

    public boolean isConfigured() {
        return Boolean.TRUE.equals(enabled)
            && StringUtils.isNotEmpty(accessKeyId)
            && StringUtils.isNotEmpty(accessKeySecret)
            && StringUtils.isNotEmpty(endpoint);
    }
}
