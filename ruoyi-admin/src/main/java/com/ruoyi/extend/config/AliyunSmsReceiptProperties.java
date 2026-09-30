package com.ruoyi.extend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "aliyun.sms.receipt")
public class AliyunSmsReceiptProperties {
    /** 控制台 HTTP 回执 URL 路径中的随机令牌；未配置时拒绝全部回执。 */
    private String callbackToken;
}
